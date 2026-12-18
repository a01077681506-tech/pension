package com.mapdashboard.auth;

import com.mapdashboard.TestUsers;
import com.mapdashboard.place.PlaceDtos.PlaceRequest;
import com.mapdashboard.place.PlaceDtos.RoomRequest;
import com.mapdashboard.place.PlaceRepository;
import com.mapdashboard.place.PlaceService;
import com.mapdashboard.status.StatusCategory;
import com.mapdashboard.status.StatusTypeRepository;
import com.mapdashboard.user.AppUser;
import com.mapdashboard.user.AppUserRepository;
import com.mapdashboard.user.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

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
 * 권한 테스트: 누가 어디까지 할 수 있나.
 *
 *   관리자 A ── 숙소 A1 (청소부·알바 배정), 숙소 A2 (배정 없음)
 *   관리자 B ── 숙소 B
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PermissionTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PlaceRepository placeRepo;
    @Autowired PlaceService places;
    @Autowired StatusTypeRepository statusTypes;
    @Autowired PasswordEncoder encoder;

    LoginUser adminA, adminB, cleaner, partTimer;
    Long placeA1, placeA2, placeB;
    Long roomA1, roomA2, roomB;
    Long doneStatus;

    @BeforeEach
    void setUp() {
        AppUser a = TestUsers.admin(users, encoder);
        AppUser b = TestUsers.admin(users, encoder);
        AppUser c = TestUsers.worker(users, encoder, Role.CLEANER, a);
        AppUser p = TestUsers.worker(users, encoder, Role.PART_TIMER, a);
        adminA = new LoginUser(a);
        adminB = new LoginUser(b);
        cleaner = new LoginUser(c);
        partTimer = new LoginUser(p);

        placeA1 = places.createPlace(adminA, new PlaceRequest("A1")).id();
        placeA2 = places.createPlace(adminA, new PlaceRequest("A2")).id();
        placeB = places.createPlace(adminB, new PlaceRequest("B")).id();
        roomA1 = places.createRoom(adminA, placeA1, room()).id();
        roomA2 = places.createRoom(adminA, placeA2, room()).id();
        roomB = places.createRoom(adminB, placeB, room()).id();

        // 배정 화면은 7-3 에서 만든다. 지금은 직접 배정
        placeRepo.findById(placeA1).orElseThrow().getWorkers().addAll(java.util.List.of(c, p));
        placeRepo.flush();

        doneStatus = statusTypes.findAll().stream()
                .filter(t -> t.getCategory() == StatusCategory.DONE).findFirst().orElseThrow().getId();
    }

    private static RoomRequest room() {
        return new RoomRequest("101호", 37.5660, 126.9780, 37.5661, 126.9781);
    }

    /** "이 사람으로 로그인한 상태" + CSRF 토큰 */
    private static RequestPostProcessor as(LoginUser u) {
        return request -> csrf().postProcessRequest(user(u).postProcessRequest(request));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder b, String body) {
        return b.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private String doneBody() {
        return "{\"statusTypeId\":" + doneStatus + "}";
    }

    // ---------------- 관리자 ----------------

    @Test
    void 관리자는_자기_숙소만_목록에_보인다() throws Exception {
        mvc.perform(get("/api/places").with(as(adminA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", contains("A1", "A2")));
    }

    @Test
    void 관리자가_남의_숙소에_손대면_404() throws Exception {
        mvc.perform(get("/api/places/" + placeB + "/rooms").with(as(adminA))).andExpect(status().isNotFound());
        mvc.perform(json(put("/api/places/" + placeB), "{\"name\":\"x\"}").with(as(adminA))).andExpect(status().isNotFound());
        mvc.perform(delete("/api/places/" + placeB).with(as(adminA))).andExpect(status().isNotFound());
        mvc.perform(post("/api/places/" + placeB + "/status-reset").with(as(adminA))).andExpect(status().isNotFound());
        mvc.perform(json(post("/api/places/" + placeB + "/rooms"), "{\"name\":\"x\",\"south\":37.5,\"west\":126.9,\"north\":37.6,\"east\":127.0}")
                .with(as(adminA))).andExpect(status().isNotFound());
        mvc.perform(json(put("/api/rooms/" + roomB + "/status"), doneBody()).with(as(adminA))).andExpect(status().isNotFound());
        mvc.perform(delete("/api/rooms/" + roomB).with(as(adminA))).andExpect(status().isNotFound());
        mvc.perform(get("/api/rooms/" + roomB + "/status-history").with(as(adminA))).andExpect(status().isNotFound());
    }

    // ---------------- 청소부·알바 ----------------

    @Test
    void 청소부는_배정된_숙소만_보인다() throws Exception {
        mvc.perform(get("/api/places").with(as(cleaner)))
                .andExpect(jsonPath("$[*].name", contains("A1")));
        mvc.perform(get("/api/places/" + placeA1 + "/rooms").with(as(cleaner))).andExpect(status().isOk());
        mvc.perform(get("/api/places/" + placeA2 + "/rooms").with(as(cleaner))).andExpect(status().isNotFound());
        mvc.perform(json(put("/api/rooms/" + roomA2 + "/status"), doneBody()).with(as(cleaner))).andExpect(status().isNotFound());
    }

    @Test
    void 청소부는_상태_변경만_할_수_있다() throws Exception {
        mvc.perform(json(put("/api/rooms/" + roomA1 + "/status"), doneBody()).with(as(cleaner)))
                .andExpect(status().isOk());

        // 나머지는 전부 403 (배정된 숙소라도)
        mvc.perform(json(post("/api/places"), "{\"name\":\"x\"}").with(as(cleaner))).andExpect(status().isForbidden());
        mvc.perform(json(put("/api/places/" + placeA1), "{\"name\":\"x\"}").with(as(cleaner))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/places/" + placeA1).with(as(cleaner))).andExpect(status().isForbidden());
        mvc.perform(post("/api/places/" + placeA1 + "/status-reset").with(as(cleaner))).andExpect(status().isForbidden());
        mvc.perform(json(post("/api/places/" + placeA1 + "/rooms"), "{\"name\":\"x\"}").with(as(cleaner))).andExpect(status().isForbidden());
        mvc.perform(json(put("/api/rooms/" + roomA1), "{\"name\":\"x\"}").with(as(cleaner))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/rooms/" + roomA1).with(as(cleaner)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("권한이 없습니다."));
    }

    @Test
    void 알바도_상태를_바꿀_수_있고_이력에_이름이_남는다() throws Exception {
        mvc.perform(json(put("/api/rooms/" + roomA1 + "/status"), doneBody()).with(as(partTimer)))
                .andExpect(status().isOk());

        mvc.perform(get("/api/rooms/" + roomA1 + "/status-history").with(as(adminA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].changedByName").value(partTimer.displayName()));
    }
}
