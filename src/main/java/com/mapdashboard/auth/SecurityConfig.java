package com.mapdashboard.auth;

import com.mapdashboard.common.ApiExceptionHandler.ErrorResponse;
import com.mapdashboard.user.AppUser;
import com.mapdashboard.user.AppUserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.csrf.CsrfException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;

/**
 * 보안 설정: "누가 어디에 들어올 수 있나"
 *
 * 방식: 세션 로그인
 *   1. 화면이 /api/login 으로 아이디·비밀번호를 보낸다
 *   2. 맞으면 서버가 세션을 만들고, 브라우저에 세션 번호(JSESSIONID 쿠키)를 준다
 *   3. 그 뒤 요청마다 브라우저가 쿠키를 자동으로 붙여 보내므로, 서버는 누가 보냈는지 안다
 *
 * CSRF(사이트 간 요청 위조) 방어:
 *   쿠키는 "자동으로" 붙기 때문에, 나쁜 사이트가 몰래 우리 서버로 요청을 보내게 만들 수 있다.
 *   그래서 서버가 XSRF-TOKEN 쿠키로 비밀 토큰을 주고, 화면(app.js)은 상태를 바꾸는 요청마다
 *   그 값을 X-XSRF-TOKEN 헤더에 직접 적어 보낸다. 다른 사이트는 우리 쿠키를 읽을 수 없어서 따라 할 수 없다.
 */
@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JsonMapper json, AppUserRepository users,
                                                   LoginAttemptService loginAttempts) throws Exception {
        http
            // 세션에서 로그인 정보를 꺼낸 직후, 그 계정이 잠기거나 지워지지 않았는지 확인 (AccountCheckFilter 설명 참고)
            .addFilterAfter(new AccountCheckFilter(users), SecurityContextHolderFilter.class)

            .authorizeHttpRequests(auth -> auth
                // 화면 파일은 누구나 받을 수 있다 (안에 비밀이 없음. 데이터는 전부 /api 뒤에 있다)
                .requestMatchers("/", "/index.html", "/login.html", "/css/**", "/js/**", "/react/**", "/favicon.ico", "/error",
                                 "/api/csrf").permitAll()
                // 청소부·알바도 할 수 있는 것: 조회, 호실 상태 바꾸기, 내 비밀번호 바꾸기
                //  (어느 숙소인지는 PlaceAccess 가 한 번 더 본다: 배정된 숙소만)
                .requestMatchers(HttpMethod.GET, "/api/**").authenticated()
                .requestMatchers(HttpMethod.PUT, "/api/rooms/*/status").authenticated()
                .requestMatchers(HttpMethod.PUT, "/api/me/password").authenticated()   // 내 비밀번호 바꾸기는 누구나
                // 그 밖의 모든 것(만들기·수정·삭제·초기화...)은 관리자만.
                // "기본은 막고 필요한 것만 연다": 나중에 새 기능을 만들고 여기 적는 걸 잊어도, 청소부에게 열리지 않는다
                .anyRequest().hasRole("ADMIN"))

            .formLogin(form -> form
                .loginPage("/login.html")              // 로그인 화면 (Spring 기본 화면 대신)
                .loginProcessingUrl("/api/login")      // 아이디·비밀번호를 받는 주소
                .successHandler((req, res, auth) -> {
                    LoginUser me = (LoginUser) auth.getPrincipal();
                    loginAttempts.recordSuccess(me.id());   // 틀린 횟수를 0으로
                    writeJson(json, res, HttpStatus.OK, AuthController.MeResponse.of(me));
                })
                .failureHandler((req, res, e) ->
                        writeJson(json, res, HttpStatus.UNAUTHORIZED, new ErrorResponse(loginFailureMessage(req, e, loginAttempts))))
                .permitAll())

            .logout(logout -> logout
                .logoutUrl("/api/logout")
                .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))

            .csrf(csrf -> csrf.spa())   // 화면이 JS(fetch)로 요청하는 앱에 맞춘 CSRF 설정 (XSRF-TOKEN 쿠키)

            // 로그인 화면으로 "이동"시키는 대신 JSON 으로 알려 준다. 이동은 화면(app.js)이 한다
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((req, res, e) ->
                        writeJson(json, res, HttpStatus.UNAUTHORIZED, new ErrorResponse("로그인이 필요합니다.")))
                .accessDeniedHandler((req, res, e) -> writeJson(json, res, HttpStatus.FORBIDDEN, new ErrorResponse(
                        e instanceof CsrfException
                                ? "보안 확인이 만료되었습니다. 새로고침 후 다시 시도해 주세요."
                                : "권한이 없습니다."))));

        return http.build();
    }

    /**
     * 로그인 실패 메시지. 비밀번호를 틀린 경우에만 횟수를 센다 (LoginAttemptService)
     *  - LockedException   : 잠긴 계정 (관리자가 잠갔거나, 초기화로 잠긴 알바, 5번 틀린 청소부·알바)
     *  - DisabledException : 5번 틀려 10분 동안 막힌 관리자 (LoginUser.isEnabled)
     *  - 그 밖(BadCredentials): 아이디가 없거나 비밀번호가 틀림 → 같은 메시지 (어떤 아이디가 있는지 숨김)
     */
    private static String loginFailureMessage(HttpServletRequest req, AuthenticationException e, LoginAttemptService loginAttempts) {
        if (e instanceof LockedException) return LOCKED_MESSAGE;
        if (e instanceof DisabledException) return BLOCKED_MESSAGE;
        return switch (loginAttempts.recordFailure(req.getParameter("username"))) {
            case LOCKED -> "비밀번호를 " + AppUser.MAX_FAILED_LOGINS + "번 틀려 계정이 잠겼습니다. 관리자에게 잠금 해제를 요청해 주세요.";
            case BLOCKED -> BLOCKED_MESSAGE;
            case COUNTED -> "아이디 또는 비밀번호가 맞지 않습니다.";
        };
    }

    private static final String LOCKED_MESSAGE = "잠긴 계정입니다. 관리자에게 잠금 해제를 요청해 주세요.";
    private static final String BLOCKED_MESSAGE = "비밀번호를 " + AppUser.MAX_FAILED_LOGINS + "번 틀려 "
            + AppUser.ADMIN_LOGIN_BLOCK.toMinutes() + "분 동안 로그인할 수 없습니다. 잠시 뒤에 다시 시도해 주세요.";

    /** 비밀번호를 BCrypt 로 암호화·비교한다. 같은 비밀번호도 매번 다른 해시가 나와서, 해시만 보고는 원문을 알 수 없다 */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private static void writeJson(JsonMapper json, HttpServletResponse res, HttpStatus status, Object body) throws IOException {
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        json.writeValue(res.getOutputStream(), body);
    }
}
