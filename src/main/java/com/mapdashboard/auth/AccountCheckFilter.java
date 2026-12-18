package com.mapdashboard.auth;

import com.mapdashboard.user.AppUserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 요청마다 "이 계정이 아직 쓸 수 있나?"를 DB 에서 확인한다.
 *
 * 왜 필요한가: 로그인 정보는 세션에 저장돼 있어서, 로그인한 뒤에 계정이 잠기거나 삭제돼도
 * 세션은 그대로 살아 있다. 그러면 잠긴 알바가 이미 열어 둔 화면으로 계속 일할 수 있다.
 * 숙소 초기화로 로그아웃된 청소부·알바도 여기서 끊는다 (users.sessions_revoked_at 보다 먼저 로그인한 세션).
 * → 잠겼거나 삭제됐거나 로그아웃된 계정이면 세션을 끝내고 "로그인 안 한 사람"으로 처리한다 (화면은 로그인 화면으로 이동).
 *
 * 비용: 요청마다 번호(PK)로 한 줄 읽기. 동시 접속 100명 이하라 부담이 없다.
 * SecurityConfig 에서 직접 끼워 넣는다 (@Component 로 만들면 Spring 이 한 번 더 등록해서 두 번 돈다).
 */
public class AccountCheckFilter extends OncePerRequestFilter {

    private final AppUserRepository users;

    public AccountCheckFilter(AppUserRepository users) {
        this.users = users;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof LoginUser me) {
            boolean usable = users.findById(me.id()).map(u -> !u.isLocked() && !u.isSessionRevoked(me.loginAt())).orElse(false);
            if (!usable) {
                SecurityContextHolder.clearContext();
                HttpSession session = request.getSession(false);
                if (session != null) session.invalidate();
            }
        }
        chain.doFilter(request, response);
    }
}
