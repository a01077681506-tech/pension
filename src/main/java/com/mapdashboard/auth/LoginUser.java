package com.mapdashboard.auth;

import com.mapdashboard.user.AppUser;
import com.mapdashboard.user.Role;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/**
 * "지금 로그인한 사람" 정보. 로그인에 성공하면 세션에 이 객체가 저장된다.
 *
 * 엔티티(AppUser)를 그대로 세션에 넣지 않는 이유:
 *  세션은 요청이 끝나도 계속 살아 있는데, 엔티티는 DB 연결(트랜잭션) 안에서만 쓰도록 만든 객체라서.
 *  그래서 꼭 필요한 값만 복사해 둔 작은 객체를 따로 만든다.
 *
 * Controller 에서는 @AuthenticationPrincipal LoginUser me 로 받아 쓴다.
 */
public class LoginUser implements UserDetails, CredentialsContainer {

    private final Long id;
    private final String username;
    private final String displayName;
    private final Role role;
    private final Long teamId;     // 팀 번호 (= 대표 관리자 id). 같은 팀은 같은 숙소·계정을 본다
    private final boolean locked;
    private final boolean loginBlocked;   // 관리자가 비밀번호를 5번 틀려 잠시 막힘 (V5)
    private final Instant loginAt;        // 로그인한 시각. 초기화로 끊어야 하는 세션인지 볼 때 쓴다 (AccountCheckFilter)
    private String passwordHash;   // 로그인 확인이 끝나면 지운다 (eraseCredentials)

    /** 테스트용: 지금 로그인한 것으로 */
    public LoginUser(AppUser user) {
        this(user, Instant.now());
    }

    public LoginUser(AppUser user, Instant loginAt) {
        this.id = user.getId();
        this.username = user.getUsername();
        this.displayName = user.getDisplayName();
        this.role = user.getRole();
        this.teamId = user.getTeamId();
        this.locked = user.isLocked();
        this.loginBlocked = user.isLoginBlocked(loginAt);
        this.loginAt = loginAt;
        this.passwordHash = user.getPasswordHash();
    }

    public Long id() { return id; }
    public String displayName() { return displayName; }
    public Role role() { return role; }
    public Long teamId() { return teamId; }
    public Instant loginAt() { return loginAt; }
    public boolean isAdmin() { return role == Role.ADMIN; }

    // ----- Spring Security 가 로그인할 때 묻는 것들 -----

    @Override public String getUsername() { return username; }
    @Override public String getPassword() { return passwordHash; }

    /** 권한 이름은 "ROLE_" 로 시작하는 것이 Spring 의 약속 (hasRole("ADMIN") 이 ROLE_ADMIN 을 찾는다) */
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    /** false 면 비밀번호가 맞아도 로그인을 거절한다 (LockedException) */
    @Override public boolean isAccountNonLocked() { return !locked; }

    /**
     * false 면 비밀번호가 맞아도 로그인을 거절한다 (DisabledException).
     * 관리자가 비밀번호를 5번 틀려 10분 동안 막힌 경우에 쓴다. 잠금(locked)과 메시지를 다르게 보여 주려고 따로 둔다
     */
    @Override public boolean isEnabled() { return !loginBlocked; }

    @Override public void eraseCredentials() { this.passwordHash = null; }
}
