package com.mapdashboard.auth;

import com.mapdashboard.live.LiveEvents.AccountDisabled;
import com.mapdashboard.user.AppUser.FailedLogin;
import com.mapdashboard.user.AppUserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/**
 * 로그인 시도 제한 (코드 리뷰 A1).
 *
 * 비밀번호가 4자 이상이라, 막지 않으면 프로그램으로 수만 번 시도해서 맞힐 수 있다.
 * 그래서 연달아 5번 틀리면:
 *   - 청소부·알바 → 계정 잠금 (관리자가 계정 관리에서 풀어 준다)
 *   - 관리자     → 10분 동안 로그인 막기 (대표 관리자를 잠그면 앱 안에서 풀어 줄 사람이 없어서)
 * 로그인에 성공하면 틀린 횟수는 0으로 돌아간다.
 *
 * SecurityConfig 의 로그인 성공·실패 처리에서 부른다.
 */
@Service
@Transactional
public class LoginAttemptService {

    private final AppUserRepository users;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public LoginAttemptService(AppUserRepository users, ApplicationEventPublisher events, Clock clock) {
        this.users = users;
        this.events = events;
        this.clock = clock;
    }

    /** 비밀번호를 틀렸다. 없는 아이디면 셀 것이 없으므로 그냥 COUNTED */
    public FailedLogin recordFailure(String username) {
        String name = username == null ? "" : username.strip();
        return users.findByUsername(name).map(user -> {
            FailedLogin result = user.recordFailedLogin(clock.instant());
            // 이미 다른 기기에서 로그인해 있던 세션·실시간 연결도 끊는다 (잠금과 똑같이)
            if (result == FailedLogin.LOCKED) events.publishEvent(new AccountDisabled(user.getId()));
            return result;
        }).orElse(FailedLogin.COUNTED);
    }

    public void recordSuccess(Long userId) {
        users.findById(userId).ifPresent(user -> user.recordSuccessfulLogin());
    }
}
