package com.mapdashboard.auth;

import com.mapdashboard.user.AppUserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/**
 * 로그인할 때 Spring Security 가 "이 아이디의 계정을 가져와 줘" 하고 부르는 곳.
 * 비밀번호 비교는 Spring Security 가 직접 한다 (우리는 계정만 찾아 주면 된다).
 */
@Service
public class LoginUserDetailsService implements UserDetailsService {

    private final AppUserRepository users;
    private final Clock clock;

    public LoginUserDetailsService(AppUserRepository users, Clock clock) {
        this.users = users;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) {
        return users.findByUsername(username == null ? "" : username.strip())
                .map(u -> new LoginUser(u, clock.instant()))
                // 이 메시지는 화면에 나가지 않는다. Spring 이 "아이디가 없음"을 "비밀번호 틀림"과 똑같이 바꿔 준다
                // (어떤 아이디가 있는지 남이 알아내지 못하게)
                .orElseThrow(() -> new UsernameNotFoundException("없는 아이디"));
    }
}
