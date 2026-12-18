package com.mapdashboard.user;

import com.mapdashboard.TestUsers;
import com.mapdashboard.auth.LoginUser;
import com.mapdashboard.place.PlaceDtos.PlaceRequest;
import com.mapdashboard.place.PlaceDtos.RoomRequest;
import com.mapdashboard.place.PlaceService;
import com.mapdashboard.status.StatusCategory;
import com.mapdashboard.status.StatusTypeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 계정 관리 테스트.
 *   팀 A: 대표 관리자 A ── 숙소 P1, P2
 *   팀 B: 대표 관리자 B ── 숙소 Q
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AccountTest {

    static final String PW = "pass1234";

    @Autowired MockMvc mvc;
    @Autowired JsonMapper json;
    @Autowired AppUserRepository users;
    @Autowired PlaceService places;
    @Autowired StatusTypeRepository statusTypes;
    @Autowired PasswordEncoder encoder;

    LoginUser adminA, adminB;
    Long p1, p2, q;

    @BeforeEach
    void setUp() {
        adminA = new LoginUser(TestUsers.admin(users, encoder));
        adminB = new LoginUser(TestUsers.admin(users, encoder));
        p1 = places.createPlace(adminA, new PlaceRequest("P1")).id();
        p2 = places.createPlace(adminA, new PlaceRequest("P2")).id();
        q = places.createPlace(adminB, new PlaceRequest("Q")).id();
    }

    // ---------------- 도우미 ----------------

    private static RequestPostProcessor as(LoginUser u) {
        return request -> csrf().postProcessRequest(user(u).postProcessRequest(request));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder b, String body) {
        return b.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String body(String username, String name, String role, String password, Long... placeIds) {
        StringBuilder ids = new StringBuilder();
        for (Long id : placeIds) ids.append(ids.isEmpty() ? "" : ",").append(id);
        return "{\"username\":\"" + username + "\",\"displayName\":\"" + name + "\",\"role\":\"" + role
                + "\",\"password\":\"" + password + "\",\"placeIds\":[" + ids + "]}";
    }

    private ResultActions createAs(LoginUser admin, String body) throws Exception {
        return mvc.perform(json(post("/api/accounts"), body).with(as(admin)));
    }

    /** 계정을 만들고 그 계정을 돌려준다 (비밀번호는 PW) */
    private AppUser create(LoginUser admin, String role, Long... placeIds) throws Exception {
        String res = createAs(admin, body(TestUsers.uniqueName("u"), "일꾼", role, PW, placeIds))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return users.findById(json.readTree(res).get("id").asLong()).orElseThrow();
    }

    private MockHttpSession login(String username, String password, int expected) throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/login").session(session).with(csrf()).param("username", username).param("password", password))
                .andExpect(status().is(expected));
        return session;
    }

    // ---------------- 만들기·목록 ----------------

    @Test
    void 관리자가_정한_비밀번호로_로그인되고_배정된_숙소만_보인다() throws Exception {
        AppUser c = create(adminA, "CLEANER", p1);
        MockHttpSession session = login(c.getUsername(), PW, 200);
        mvc.perform(get("/api/places").session(session)).andExpect(jsonPath("$[*].name", contains("P1")));
    }

    @Test
    void 목록에는_우리_팀만_대표가_맨_앞에_비밀번호_없이_나온다() throws Exception {
        create(adminA, "CLEANER", p1, p2);
        create(adminB, "CLEANER", q);

        mvc.perform(get("/api/accounts").with(as(adminA)))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].teamRoot").value(true))
                .andExpect(jsonPath("$[0].me").value(true))
                .andExpect(jsonPath("$[1].placeIds", contains(p1.intValue(), p2.intValue())))
                .andExpect(jsonPath("$[1].passwordHash").doesNotExist());
    }

    @Test
    void 잘못된_입력은_거절한다() throws Exception {
        AppUser c = create(adminA, "CLEANER");
        createAs(adminA, body(c.getUsername(), "중복", "CLEANER", PW)).andExpect(status().isConflict());
        createAs(adminA, body("a b", "공백", "CLEANER", PW)).andExpect(status().isBadRequest());
        createAs(adminA, body(TestUsers.uniqueName("x"), "  ", "CLEANER", PW)).andExpect(status().isBadRequest());
        createAs(adminA, body(TestUsers.uniqueName("x"), "짧은비번", "CLEANER", "123")).andExpect(status().isBadRequest());
        createAs(adminA, body(TestUsers.uniqueName("x"), "남의숙소", "CLEANER", PW, q)).andExpect(status().isNotFound());
    }

    // ---------------- 공동 관리자 ----------------

    @Test
    void 공동_관리자는_같은_숙소와_계정을_함께_관리한다() throws Exception {
        LoginUser coAdmin = new LoginUser(create(adminA, "ADMIN"));

        // 대표의 숙소가 보이고, 공동 관리자가 만든 숙소는 대표에게도 보인다
        mvc.perform(get("/api/places").with(as(coAdmin))).andExpect(jsonPath("$[*].name", contains("P1", "P2")));
        mvc.perform(json(post("/api/places"), "{\"name\":\"P3\"}").with(as(coAdmin))).andExpect(status().isCreated());
        mvc.perform(get("/api/places").with(as(adminA))).andExpect(jsonPath("$[*].name", contains("P1", "P2", "P3")));

        // 공동 관리자가 만든 청소부도 같은 팀 → 대표가 관리할 수 있다
        AppUser c = create(coAdmin, "CLEANER", p1);
        mvc.perform(post("/api/accounts/" + c.getId() + "/lock").with(as(adminA))).andExpect(status().isOk());

        // 다른 팀은 여전히 안 보인다
        mvc.perform(get("/api/places/" + q + "/rooms").with(as(coAdmin))).andExpect(status().isNotFound());
    }

    @Test
    void 대표_관리자와_내_계정은_계정_관리에서_바꿀_수_없다() throws Exception {
        LoginUser coAdmin = new LoginUser(create(adminA, "ADMIN"));
        mvc.perform(post("/api/accounts/" + adminA.id() + "/lock").with(as(coAdmin))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/accounts/" + adminA.id()).with(as(coAdmin))).andExpect(status().isForbidden());
        mvc.perform(json(put("/api/accounts/" + adminA.id() + "/password"), "{\"password\":\"hack\"}").with(as(coAdmin)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/accounts/" + coAdmin.id() + "/lock").with(as(coAdmin))).andExpect(status().isBadRequest());

        // 대표는 공동 관리자를 관리할 수 있다
        mvc.perform(post("/api/accounts/" + coAdmin.id() + "/lock").with(as(adminA))).andExpect(status().isOk());
    }

    @Test
    void 청소부를_관리자로_바꿀_수는_없다() throws Exception {
        AppUser c = create(adminA, "CLEANER");
        mvc.perform(json(put("/api/accounts/" + c.getId()), body("", "승진", "ADMIN", "")).with(as(adminA)))
                .andExpect(status().isBadRequest());
    }

    // ---------------- 권한 ----------------

    @Test
    void 다른_팀_계정은_건드릴_수_없다() throws Exception {
        AppUser bWorker = create(adminB, "CLEANER", q);
        mvc.perform(post("/api/accounts/" + bWorker.getId() + "/unlock").with(as(adminA))).andExpect(status().isNotFound());
        mvc.perform(delete("/api/accounts/" + bWorker.getId()).with(as(adminA))).andExpect(status().isNotFound());
        mvc.perform(json(put("/api/accounts/" + bWorker.getId() + "/password"), "{\"password\":\"abcd\"}").with(as(adminA)))
                .andExpect(status().isNotFound());
    }

    @Test
    void 청소부는_계정_관리를_할_수_없다() throws Exception {
        LoginUser cleaner = new LoginUser(create(adminA, "CLEANER", p1));
        mvc.perform(get("/api/accounts").with(as(cleaner))).andExpect(status().isForbidden());   // GET 이라도 서비스가 막음
        createAs(cleaner, body(TestUsers.uniqueName("x"), "몰래", "ADMIN", PW)).andExpect(status().isForbidden());
    }

    // ---------------- 수정·잠금·비밀번호·삭제 ----------------

    @Test
    void 수정하면_이름_역할_배정이_바뀐다() throws Exception {
        AppUser w = create(adminA, "CLEANER", p1);
        mvc.perform(json(put("/api/accounts/" + w.getId()), body("무시됨", "새이름", "PART_TIMER", "", p2)).with(as(adminA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("새이름"))
                .andExpect(jsonPath("$.role").value("PART_TIMER"))
                .andExpect(jsonPath("$.placeIds", contains(p2.intValue())));
    }

    @Test
    void 초기화하면_우리_팀_알바만_잠기고_풀어주면_다시_로그인된다() throws Exception {
        LoginUser coAdmin = new LoginUser(create(adminA, "ADMIN"));
        AppUser alba = create(coAdmin, "PART_TIMER");       // 공동 관리자가 만든 알바도 팀 알바
        AppUser cleaner = create(adminA, "CLEANER", p1);
        AppUser otherAlba = create(adminB, "PART_TIMER", q);

        mvc.perform(post("/api/places/" + p1 + "/status-reset").with(as(adminA)))
                .andExpect(jsonPath("$.lockedPartTimers").value(1));

        login(alba.getUsername(), PW, 401);
        login(cleaner.getUsername(), PW, 200);
        login(otherAlba.getUsername(), PW, 200);
        login(coAdmin.getUsername(), PW, 200);              // 관리자는 잠기지 않는다

        mvc.perform(post("/api/accounts/" + alba.getId() + "/unlock").with(as(adminA)))
                .andExpect(jsonPath("$.locked").value(false));
        login(alba.getUsername(), PW, 200);
    }

    @Test
    void 로그인해_있던_알바도_잠기면_바로_끊긴다() throws Exception {
        AppUser alba = create(adminA, "PART_TIMER", p1);
        MockHttpSession session = login(alba.getUsername(), PW, 200);
        mvc.perform(get("/api/me").session(session)).andExpect(status().isOk());

        mvc.perform(post("/api/places/" + p1 + "/status-reset").with(as(adminA))).andExpect(status().isOk());

        mvc.perform(get("/api/me").session(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void 초기화하면_청소부도_로그아웃되고_다시_로그인할_수_있다_관리자는_그대로() throws Exception {
        LoginUser coAdmin = new LoginUser(create(adminA, "ADMIN"));
        AppUser cleaner = create(adminA, "CLEANER", p1);
        AppUser otherCleaner = create(adminB, "CLEANER", q);
        MockHttpSession cleanerSession = login(cleaner.getUsername(), PW, 200);
        MockHttpSession coAdminSession = login(coAdmin.getUsername(), PW, 200);
        MockHttpSession otherSession = login(otherCleaner.getUsername(), PW, 200);

        mvc.perform(post("/api/places/" + p1 + "/status-reset").with(as(adminA))).andExpect(status().isOk());

        mvc.perform(get("/api/me").session(cleanerSession)).andExpect(status().isUnauthorized());   // 로그아웃됨
        mvc.perform(get("/api/me").session(coAdminSession)).andExpect(status().isOk());             // 관리자는 그대로
        mvc.perform(get("/api/me").session(otherSession)).andExpect(status().isOk());               // 다른 팀은 그대로

        MockHttpSession again = login(cleaner.getUsername(), PW, 200);   // 잠기지는 않았으니 다시 로그인된다
        mvc.perform(get("/api/me").session(again)).andExpect(status().isOk());
    }

    @Test
    void 관리자가_비밀번호를_새로_정해_주면_예전_비밀번호는_안_된다() throws Exception {
        AppUser c = create(adminA, "CLEANER");
        mvc.perform(json(put("/api/accounts/" + c.getId() + "/password"), "{\"password\":\"newpass\"}").with(as(adminA)))
                .andExpect(status().isNoContent());
        login(c.getUsername(), PW, 401);
        login(c.getUsername(), "newpass", 200);
    }

    @Test
    void 누구나_내_비밀번호를_바꿀_수_있다_지금_비밀번호를_알아야_한다() throws Exception {
        AppUser c = create(adminA, "CLEANER", p1);
        LoginUser cleaner = new LoginUser(c);
        mvc.perform(json(put("/api/me/password"), "{\"currentPassword\":\"wrong\",\"newPassword\":\"mine99\"}").with(as(cleaner)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("지금 비밀번호가 맞지 않습니다."));
        mvc.perform(json(put("/api/me/password"), "{\"currentPassword\":\"" + PW + "\",\"newPassword\":\"mine99\"}").with(as(cleaner)))
                .andExpect(status().isNoContent());
        login(c.getUsername(), "mine99", 200);
    }

    @Test
    void 계정을_지우면_로그인은_안_되고_이력에는_이름이_남는다() throws Exception {
        AppUser c = create(adminA, "CLEANER", p1);
        Long room = places.createRoom(adminA, p1, new RoomRequest("101호", 37.5660, 126.9780, 37.5661, 126.9781)).id();
        Long done = statusTypes.findAll().stream().filter(t -> t.getCategory() == StatusCategory.DONE).findFirst().orElseThrow().getId();
        mvc.perform(json(put("/api/rooms/" + room + "/status"), "{\"statusTypeId\":" + done + "}").with(as(new LoginUser(c))))
                .andExpect(status().isOk());

        mvc.perform(delete("/api/accounts/" + c.getId()).with(as(adminA))).andExpect(status().isNoContent());

        login(c.getUsername(), PW, 401);
        mvc.perform(get("/api/accounts").with(as(adminA))).andExpect(jsonPath("$.length()").value(1));   // 대표만 남음
        mvc.perform(get("/api/rooms/" + room + "/status-history").with(as(adminA)))
                .andExpect(jsonPath("$[0].changedByName").value("일꾼"));
    }
}
