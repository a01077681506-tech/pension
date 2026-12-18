package com.mapdashboard.auth;

import com.mapdashboard.TestUsers;
import com.mapdashboard.user.AppUser;
import com.mapdashboard.user.AppUserRepository;
import com.mapdashboard.user.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 로그인 테스트.
 * MockMvc: 진짜 서버를 띄우지 않고, 브라우저가 요청을 보낸 것처럼 흉내 내서 응답을 확인하는 도구.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;

    /** 로그인 요청을 보내고, 성공하면 그 세션(로그인 상태)을 돌려준다 */
    private MockHttpSession login(String username, String password, int expectedStatus) throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/login").session(session).with(csrf())
                        .param("username", username).param("password", password))
                .andExpect(status().is(expectedStatus));
        return session;
    }

    @Test
    void 로그인하지_않으면_API는_401() throws Exception {
        mvc.perform(get("/api/places"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("로그인이 필요합니다."));
    }

    @Test
    void 화면_파일은_로그인_없이_받을_수_있다() throws Exception {
        mvc.perform(get("/login.html")).andExpect(status().isOk());
        mvc.perform(get("/js/app.js")).andExpect(status().isOk());
    }

    @Test
    void 로그인하면_내_정보를_볼_수_있다() throws Exception {
        AppUser admin = TestUsers.admin(users, encoder);
        MockHttpSession session = login(admin.getUsername(), TestUsers.PASSWORD, 200);

        mvc.perform(get("/api/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(admin.getUsername()))
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void 비밀번호가_틀리면_401() throws Exception {
        AppUser admin = TestUsers.admin(users, encoder);
        mvc.perform(post("/api/login").with(csrf())
                        .param("username", admin.getUsername()).param("password", "wrong"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("아이디 또는 비밀번호가 맞지 않습니다."));
    }

    @Test
    void 없는_아이디도_똑같은_메시지() throws Exception {
        mvc.perform(post("/api/login").with(csrf())
                        .param("username", "no-such-user-xyz").param("password", "whatever"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("아이디 또는 비밀번호가 맞지 않습니다."));
    }

    @Test
    void 잠긴_계정은_로그인할_수_없다() throws Exception {
        AppUser admin = TestUsers.admin(users, encoder);
        admin.lock();
        users.flush();
        mvc.perform(post("/api/login").with(csrf())
                        .param("username", admin.getUsername()).param("password", TestUsers.PASSWORD))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("잠긴 계정입니다. 관리자에게 잠금 해제를 요청해 주세요."));
    }

    // ---------------- 로그인 시도 제한 (5번 틀리면) ----------------

    @Autowired jakarta.persistence.EntityManager em;

    private void loginExpectMessage(String username, String password, String message) throws Exception {
        mvc.perform(post("/api/login").with(csrf()).param("username", username).param("password", password))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(message));
    }

    @Test
    void 청소부가_비밀번호를_5번_틀리면_잠기고_관리자가_풀어주면_다시_된다() throws Exception {
        AppUser admin = TestUsers.admin(users, encoder);
        AppUser cleaner = TestUsers.worker(users, encoder, Role.CLEANER, admin);
        for (int i = 0; i < 4; i++) loginExpectMessage(cleaner.getUsername(), "wrong", "아이디 또는 비밀번호가 맞지 않습니다.");
        loginExpectMessage(cleaner.getUsername(), "wrong", "비밀번호를 5번 틀려 계정이 잠겼습니다. 관리자에게 잠금 해제를 요청해 주세요.");

        // 맞는 비밀번호도 이제 안 된다
        loginExpectMessage(cleaner.getUsername(), TestUsers.PASSWORD, "잠긴 계정입니다. 관리자에게 잠금 해제를 요청해 주세요.");

        // 관리자가 풀어 주면 (계정 관리의 "잠금 해제") 다시 로그인되고, 틀린 횟수도 0부터
        users.findById(cleaner.getId()).orElseThrow().unlock();
        users.flush();
        assertEquals(0, users.findById(cleaner.getId()).orElseThrow().getFailedLogins());
        login(cleaner.getUsername(), TestUsers.PASSWORD, 200);
    }

    @Test
    void 로그인에_성공하면_틀린_횟수가_0으로_돌아간다() throws Exception {
        AppUser admin = TestUsers.admin(users, encoder);
        AppUser cleaner = TestUsers.worker(users, encoder, Role.CLEANER, admin);
        for (int i = 0; i < 4; i++) login(cleaner.getUsername(), "wrong", 401);
        login(cleaner.getUsername(), TestUsers.PASSWORD, 200);
        for (int i = 0; i < 4; i++) login(cleaner.getUsername(), "wrong", 401);
        login(cleaner.getUsername(), TestUsers.PASSWORD, 200);   // 연달아 5번이 아니므로 잠기지 않는다
    }

    @Test
    void 관리자는_5번_틀리면_잠기지_않고_10분_동안만_막힌다() throws Exception {
        AppUser admin = TestUsers.admin(users, encoder);
        String blocked = "비밀번호를 5번 틀려 10분 동안 로그인할 수 없습니다. 잠시 뒤에 다시 시도해 주세요.";
        for (int i = 0; i < 4; i++) login(admin.getUsername(), "wrong", 401);
        loginExpectMessage(admin.getUsername(), "wrong", blocked);
        loginExpectMessage(admin.getUsername(), TestUsers.PASSWORD, blocked);   // 맞는 비밀번호도 10분 동안은 안 됨
        assertFalse(users.findById(admin.getId()).orElseThrow().isLocked(), "관리자는 잠그지 않는다");

        // 10분이 지났다고 치기: 막힌 시각을 과거로 돌린다
        users.flush();
        jdbc.update("UPDATE users SET login_blocked_until = now() - interval '1 minute' WHERE id = ?", admin.getId());
        em.clear();   // JPA 가 기억하던 옛 값 버리기
        login(admin.getUsername(), TestUsers.PASSWORD, 200);
    }

    @Test
    void CSRF_토큰_없이_상태를_바꾸는_요청은_403() throws Exception {
        AppUser admin = TestUsers.admin(users, encoder);
        MockHttpSession session = login(admin.getUsername(), TestUsers.PASSWORD, 200);

        mvc.perform(post("/api/places").session(session)
                        .contentType("application/json").content("{\"name\":\"x\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void 로그아웃하면_다시_401() throws Exception {
        AppUser admin = TestUsers.admin(users, encoder);
        MockHttpSession session = login(admin.getUsername(), TestUsers.PASSWORD, 200);

        mvc.perform(post("/api/logout").session(session).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/me").session(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void 마스터가_SQL_crypt로_만든_관리자도_로그인된다() throws Exception {
        // docs/ADMIN.md 에 적은 방법 그대로: DB 의 pgcrypto 로 비밀번호를 암호화해서 넣는다
        String username = TestUsers.uniqueName("sql-admin");
        jdbc.update("INSERT INTO users (username, password_hash, display_name, role) "
                + "VALUES (?, crypt(?, gen_salt('bf')), ?, 'ADMIN')", username, "my-secret-99", "마스터가만든관리자");

        MockHttpSession session = login(username, "my-secret-99", 200);
        mvc.perform(get("/api/me").session(session))
                .andExpect(jsonPath("$.displayName").value("마스터가만든관리자"));
    }
}
