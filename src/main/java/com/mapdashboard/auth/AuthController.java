package com.mapdashboard.auth;

import com.mapdashboard.user.Role;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 로그인 관련 API
 *
 *  POST /api/login    로그인 (Spring Security 가 직접 처리. SecurityConfig 참고)  username, password
 *  POST /api/logout   로그아웃 (Spring Security 가 직접 처리)
 *  GET  /api/me       지금 로그인한 사람. 로그인하지 않았으면 401
 *  GET  /api/csrf     CSRF 토큰 쿠키(XSRF-TOKEN) 받기. 로그인 전에도 부를 수 있다
 */
@RestController
@RequestMapping("/api")
public class AuthController {

    public record MeResponse(Long id, String username, String displayName, Role role) {
        public static MeResponse of(LoginUser u) {
            return new MeResponse(u.id(), u.getUsername(), u.displayName(), u.role());
        }
    }

    /** 토큰을 한 번 "꺼내 보면" Spring 이 응답에 XSRF-TOKEN 쿠키를 넣어 준다. 본문은 없다 */
    @GetMapping("/csrf")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void csrf(CsrfToken token) {
        token.getToken();
    }

    @GetMapping("/me")
    public MeResponse me(@AuthenticationPrincipal LoginUser me) {
        return MeResponse.of(me);
    }
}
