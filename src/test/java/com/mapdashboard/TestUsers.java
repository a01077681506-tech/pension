package com.mapdashboard;

import com.mapdashboard.user.AppUser;
import com.mapdashboard.user.AppUserRepository;
import com.mapdashboard.user.Role;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * 테스트용 계정 만들기 도우미.
 * 테스트는 @Transactional 이라 끝나면 되돌려지므로 DB 에 계정이 남지 않는다.
 */
public final class TestUsers {

    public static final String PASSWORD = "test-pass-1234";
    private static final AtomicInteger seq = new AtomicInteger();

    private TestUsers() {}

    /** 실제 계정과 겹치지 않는 아이디 (예: t-admin-1734400000000-1) */
    public static String uniqueName(String prefix) {
        return "t-" + prefix + "-" + System.currentTimeMillis() + "-" + seq.incrementAndGet();
    }

    public static AppUser admin(AppUserRepository users, PasswordEncoder encoder) {
        return users.save(AppUser.admin(uniqueName("admin"), encoder.encode(PASSWORD), "테스트관리자"));
    }

    /** 팀 계정 (공동 관리자·청소부·알바). admin = 팀 대표 */
    public static AppUser worker(AppUserRepository users, PasswordEncoder encoder, Role role, AppUser admin) {
        return users.save(AppUser.member(uniqueName(role.name().toLowerCase()), encoder.encode(PASSWORD),
                "테스트" + role.name(), role, admin));
    }
}
