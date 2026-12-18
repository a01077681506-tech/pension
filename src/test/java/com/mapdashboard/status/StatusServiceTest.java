package com.mapdashboard.status;

import com.mapdashboard.TestUsers;
import com.mapdashboard.auth.LoginUser;
import com.mapdashboard.common.ApiException;
import com.mapdashboard.config.TimeConfig;
import com.mapdashboard.place.PlaceDtos.PlaceRequest;
import com.mapdashboard.place.PlaceDtos.RoomRequest;
import com.mapdashboard.place.PlaceDtos.RoomResponse;
import com.mapdashboard.place.PlaceService;
import com.mapdashboard.status.StatusDtos.StatusChangeRequest;
import com.mapdashboard.user.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 청소 상태 규칙 테스트.
 * 가짜 시계(MutableClock)로 "지금"을 마음대로 정해서, 날짜가 지나는 상황도 바로 테스트한다.
 */
@SpringBootTest
@Transactional
class StatusServiceTest {

    /** 테스트에서 시간을 직접 움직일 수 있는 시계 */
    static class MutableClock extends Clock {
        private Instant now = Instant.now();
        void set(ZonedDateTime time) { now = time.toInstant(); }
        @Override public Instant instant() { return now; }
        @Override public ZoneId getZone() { return TimeConfig.ZONE; }
        @Override public Clock withZone(ZoneId zone) { return this; }
    }

    // 테스트할 때만 진짜 시계 대신 가짜 시계를 쓰게 한다. @Primary: 시계가 두 개면 이걸 우선
    @TestConfiguration
    static class TestClockConfig {
        @Bean @Primary MutableClock testClock() { return new MutableClock(); }
    }

    @Autowired MutableClock clock;
    @Autowired PlaceService places;
    @Autowired StatusService statuses;
    @Autowired StatusTypeRepository statusTypes;
    @Autowired RoomStatusHistoryRepository history;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;

    Long todo, inProgress, done, stay, excluded;   // 기본으로 들어 있는 상태 5개의 번호
    Long placeId;
    LoginUser admin;

    @BeforeEach
    void setUp() {
        clock.set(ZonedDateTime.of(2026, 12, 16, 10, 0, 0, 0, TimeConfig.ZONE));   // "지금" = 12월 16일 오전 10시
        for (StatusType t : statusTypes.findAll()) {
            switch (t.getName()) {
                case "청소 전" -> todo = t.getId();
                case "청소 중" -> inProgress = t.getId();
                case "청소 완료" -> done = t.getId();
                case "연박" -> stay = t.getId();
                case "작업 제외" -> excluded = t.getId();
                default -> { }
            }
        }
        admin = new LoginUser(TestUsers.admin(users, encoder));
        placeId = places.createPlace(admin, new PlaceRequest("상태테스트 숙소")).id();
    }

    private RoomResponse newRoom(String name) {
        return places.createRoom(admin, placeId, new RoomRequest(name, 37.5660, 126.9780, 37.5661, 126.9781));
    }

    private Long statusOf(RoomResponse room) {
        return places.listRooms(admin, placeId).stream().filter(r -> r.id().equals(room.id())).findFirst().orElseThrow().statusTypeId();
    }

    @Test
    void 새_호실은_청소_전으로_시작한다() {
        assertEquals(todo, newRoom("101호").statusTypeId());
    }

    @Test
    void 상태를_바꾸면_이력이_남고_같은_상태를_다시_눌러도_이력은_한_번만() {
        RoomResponse r = newRoom("101호");
        statuses.changeStatus(admin, r.id(), new StatusChangeRequest(done, null));
        statuses.changeStatus(admin, r.id(), new StatusChangeRequest(done, null));   // 같은 상태 다시

        assertEquals(done, statusOf(r));
        var list = history.findTop50ByRoomIdOrderByChangedAtDescIdDesc(r.id());
        assertEquals(1, list.size());
        assertEquals("테스트관리자", list.getFirst().getChangedByName(), "누가 바꿨는지 기록");
    }

    @Test
    void 종료일은_SKIP_상태에만_그리고_내일_이후만() {
        RoomResponse r = newRoom("101호");
        LocalDate tomorrow = LocalDate.of(2026, 12, 17);

        ApiException notSkip = assertThrows(ApiException.class,
                () -> statuses.changeStatus(admin, r.id(), new StatusChangeRequest(done, tomorrow)));
        assertEquals(HttpStatus.BAD_REQUEST, notSkip.getStatus());

        ApiException today = assertThrows(ApiException.class,
                () -> statuses.changeStatus(admin, r.id(), new StatusChangeRequest(stay, LocalDate.of(2026, 12, 16))));
        assertEquals(HttpStatus.BAD_REQUEST, today.getStatus());

        statuses.changeStatus(admin, r.id(), new StatusChangeRequest(stay, tomorrow));   // 정상
        assertEquals(stay, statusOf(r));
    }

    @Test
    void 연박_종료일이_되면_청소_전으로_자동_복귀한다() {
        RoomResponse r = newRoom("101호");
        // 2박: 12/18 체크아웃 → 12/18 이 되면 청소 필요
        statuses.changeStatus(admin, r.id(), new StatusChangeRequest(stay, LocalDate.of(2026, 12, 18)));

        clock.set(ZonedDateTime.of(2026, 12, 17, 23, 59, 0, 0, TimeConfig.ZONE));   // 하루 전 밤
        statuses.expireDueStatuses();
        assertEquals(stay, statusOf(r), "아직 종료일 전이면 그대로");

        clock.set(ZonedDateTime.of(2026, 12, 18, 0, 0, 0, 0, TimeConfig.ZONE));     // 종료일 자정
        statuses.expireDueStatuses();
        assertEquals(todo, statusOf(r), "종료일이 되면 청소 전");

        var last = history.findTop50ByRoomIdOrderByChangedAtDescIdDesc(r.id()).getFirst();
        assertEquals(RoomStatusHistory.Reason.AUTO_EXPIRE, last.getReason());
        assertNull(last.getChangedByName(), "자동 복귀는 사람이 없다");
    }

    @Test
    void 종료일_없는_작업_제외는_자동_복귀하지_않는다() {
        RoomResponse r = newRoom("101호");
        statuses.changeStatus(admin, r.id(), new StatusChangeRequest(excluded, null));

        clock.set(ZonedDateTime.of(2027, 6, 1, 0, 0, 0, 0, TimeConfig.ZONE));   // 반년 뒤
        statuses.expireDueStatuses();
        assertEquals(excluded, statusOf(r));
    }

    @Test
    void 초기화는_청소_중과_완료만_되돌리고_연박은_그대로_둔다() {
        RoomResponse a = newRoom("101호");
        RoomResponse b = newRoom("102호");
        RoomResponse c = newRoom("103호");
        RoomResponse d = newRoom("104호");
        statuses.changeStatus(admin, a.id(), new StatusChangeRequest(done, null));
        statuses.changeStatus(admin, b.id(), new StatusChangeRequest(inProgress, null));
        statuses.changeStatus(admin, c.id(), new StatusChangeRequest(stay, LocalDate.of(2026, 12, 20)));
        // d 는 이미 청소 전

        assertEquals(2, statuses.resetPlace(admin, placeId).changed(), "a, b 두 개만 바뀜");
        assertEquals(todo, statusOf(a));
        assertEquals(todo, statusOf(b));
        assertEquals(stay, statusOf(c));
        assertEquals(todo, statusOf(d));
    }

    @Test
    void 이력은_최근_50건만_최신순으로_보여준다() {
        RoomResponse r = newRoom("101호");
        for (int i = 0; i < 26; i++) {   // 청소 완료 ↔ 청소 중 52번
            statuses.changeStatus(admin, r.id(), new StatusChangeRequest(done, null));
            statuses.changeStatus(admin, r.id(), new StatusChangeRequest(inProgress, null));
        }
        var list = statuses.history(admin, r.id());
        assertEquals(50, list.size());
        assertEquals(inProgress, list.getFirst().toStatusId(), "가장 최근 것이 맨 앞");
        assertEquals("테스트관리자", list.getFirst().changedByName());
    }
}
