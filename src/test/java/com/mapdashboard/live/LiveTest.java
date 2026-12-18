package com.mapdashboard.live;

import com.mapdashboard.TestUsers;
import com.mapdashboard.auth.LoginUser;
import com.mapdashboard.live.LiveEvents.AccountDisabled;
import com.mapdashboard.live.LiveEvents.RoomChanged;
import com.mapdashboard.live.LiveEvents.RoomDeleted;
import com.mapdashboard.live.LiveEvents.WorkersLoggedOut;
import com.mapdashboard.place.PlaceDtos.PlaceRequest;
import com.mapdashboard.place.PlaceDtos.RoomRequest;
import com.mapdashboard.place.PlaceRepository;
import com.mapdashboard.place.PlaceService;
import com.mapdashboard.status.StatusCategory;
import com.mapdashboard.status.StatusDtos.StatusChangeRequest;
import com.mapdashboard.status.StatusService;
import com.mapdashboard.status.StatusTypeRepository;
import com.mapdashboard.user.AccountService;
import com.mapdashboard.user.AppUser;
import com.mapdashboard.user.AppUserRepository;
import com.mapdashboard.user.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 실시간 알림 테스트.
 *  - 서비스가 바뀐 일을 빠짐없이 알리는지 (@RecordApplicationEvents: 방송된 "일"을 녹화해 둔다)
 *  - 볼 수 있는 사람에게만 가는지
 */
@SpringBootTest
@Transactional
@RecordApplicationEvents
class LiveTest {

    @Autowired ApplicationEvents recorded;
    @Autowired LiveHub hub;
    @Autowired AppUserRepository users;
    @Autowired PlaceRepository placeRepo;
    @Autowired PlaceService places;
    @Autowired StatusService statuses;
    @Autowired AccountService accounts;
    @Autowired StatusTypeRepository statusTypes;
    @Autowired PasswordEncoder encoder;

    LoginUser admin;
    AppUser adminEntity;
    Long placeId;
    Long done;

    @BeforeEach
    void setUp() {
        adminEntity = TestUsers.admin(users, encoder);
        admin = new LoginUser(adminEntity);
        placeId = places.createPlace(admin, new PlaceRequest("실시간 숙소")).id();
        done = statusTypes.findAll().stream().filter(t -> t.getCategory() == StatusCategory.DONE).findFirst().orElseThrow().getId();
    }

    private Long newRoom(String name) {
        return places.createRoom(admin, placeId, new RoomRequest(name, 37.5660, 126.9780, 37.5661, 126.9781)).id();
    }

    private <T> List<T> events(Class<T> type) {
        return recorded.stream(type).toList();
    }

    @Test
    void 호실을_만들고_바꾸고_지우면_각각_알린다() {
        Long room = newRoom("101호");
        places.updateRoom(admin, room, new RoomRequest("101호-1", 37.5660, 126.9780, 37.5661, 126.9781));
        places.deleteRoom(admin, room);

        List<RoomChanged> changed = events(RoomChanged.class);
        assertEquals(List.of("created", "updated"), changed.stream().map(RoomChanged::kind).toList());
        assertEquals("101호-1", changed.get(1).room().name());
        assertEquals(adminEntity.getId(), changed.get(0).ownerId(), "누가 받을지 정할 숙소 주인(팀)");
        assertEquals(room, events(RoomDeleted.class).getFirst().id());
    }

    @Test
    void 상태를_바꾸면_새_상태로_알린다_초기화도_호실마다() {
        Long a = newRoom("101호");
        Long b = newRoom("102호");
        statuses.changeStatus(admin, a, new StatusChangeRequest(done, null));
        statuses.changeStatus(admin, b, new StatusChangeRequest(done, null));
        recorded.clear();

        statuses.resetPlace(admin, placeId);

        List<RoomChanged> changed = events(RoomChanged.class);
        assertEquals(2, changed.size());
        assertTrue(changed.stream().noneMatch(e -> e.room().statusTypeId().equals(done)), "초기화된 상태로 알림");
    }

    @Test
    void 초기화하거나_계정을_잠그면_연결을_끊으라고_알린다() {
        AppUser alba = TestUsers.worker(users, encoder, Role.PART_TIMER, adminEntity);
        AppUser cleaner = TestUsers.worker(users, encoder, Role.CLEANER, adminEntity);

        statuses.resetPlace(admin, placeId);
        assertEquals(adminEntity.getId(), events(WorkersLoggedOut.class).getFirst().teamId(), "초기화 → 팀의 청소부·알바 연결 끊기");

        accounts.lock(admin, cleaner.getId());
        accounts.delete(admin, alba.getId());
        assertEquals(List.of(cleaner.getId(), alba.getId()), events(AccountDisabled.class).stream().map(AccountDisabled::userId).toList());
    }

    @Test
    void 볼_수_있는_사람에게만_보낸다() {
        AppUser assigned = TestUsers.worker(users, encoder, Role.CLEANER, adminEntity);
        AppUser notAssigned = TestUsers.worker(users, encoder, Role.PART_TIMER, adminEntity);
        AppUser otherAdmin = TestUsers.admin(users, encoder);
        placeRepo.findById(placeId).orElseThrow().getWorkers().add(assigned);
        placeRepo.flush();
        Long owner = adminEntity.getId();

        assertTrue(hub.canReceive(admin.id(), admin.teamId(), Role.ADMIN, placeId, owner), "같은 팀 관리자");
        assertTrue(hub.canReceive(assigned.getId(), owner, Role.CLEANER, placeId, owner), "배정된 청소부");
        assertFalse(hub.canReceive(notAssigned.getId(), owner, Role.PART_TIMER, placeId, owner), "배정 안 된 알바");
        assertFalse(hub.canReceive(otherAdmin.getId(), otherAdmin.getId(), Role.ADMIN, placeId, owner), "다른 팀 관리자");
    }
}
