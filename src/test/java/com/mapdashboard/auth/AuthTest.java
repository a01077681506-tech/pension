package com.mapdashboard.auth;

import com.mapdashboard.TestUsers;
import com.mapdashboard.user.AppUser;
import com.mapdashboard.user.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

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
