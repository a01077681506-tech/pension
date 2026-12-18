package com.mapdashboard.place;

import com.mapdashboard.TestUsers;
import com.mapdashboard.status.StatusType;
import com.mapdashboard.status.StatusTypeRepository;
import com.mapdashboard.user.AppUser;
import com.mapdashboard.user.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 숙소·호실이 DB 에 제대로 저장되고 읽히는지 확인하는 테스트.
 *
 * 실제 개발용 DB(Docker)에 접속한다. 그래서 테스트 전에 DB 가 켜져 있어야 한다.
 * @Transactional: 테스트가 끝나면 저장했던 내용을 모두 되돌린다(rollback) → DB 에 흔적이 남지 않는다.
 */
@SpringBootTest
@Transactional
class PlaceRepositoryTest {

    @Autowired PlaceRepository places;
    @Autowired RoomRepository rooms;
    @Autowired StatusTypeRepository statusTypes;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;

    AppUser owner;   // 숙소에는 주인(관리자)이 꼭 있어야 한다

    @BeforeEach
    void setUp() {
        owner = TestUsers.admin(users, encoder);
    }

    private Room newRoom(Place place, String name, double south, double west, double north, double east) {
        StatusType initial = statusTypes.findByDefaultStatusTrue().orElseThrow();
        return new Room(place, name, south, west, north, east, initial, Instant.now());
    }

    @Test
    void 숙소와_호실을_저장하고_다시_읽는다() {
        Place place = places.save(new Place("테스트 숙소", owner));
        rooms.save(newRoom(place, "102호", 37.5660, 126.9780, 37.5661, 126.9781));
        rooms.save(newRoom(place, "101호", 37.5662, 126.9780, 37.5663, 126.9781));
        rooms.flush();   // 지금 바로 DB 에 SQL 을 보내라 (원래는 트랜잭션 끝날 때 보낸다)

        assertNotNull(place.getId(), "DB 가 번호를 매겨줘야 한다");

        List<Room> found = rooms.findByPlaceIdOrderByName(place.getId());
        assertEquals(List.of("101호", "102호"), found.stream().map(Room::getName).toList(), "이름순 정렬");
        assertEquals(37.5662, found.get(0).getSouth(), 1e-9);
    }

    @Test
    void 같은_숙소에_같은_이름의_호실은_저장되지_않는다() {
        Place place = places.save(new Place("테스트 숙소", owner));
        rooms.saveAndFlush(newRoom(place, "101호", 37.5660, 126.9780, 37.5661, 126.9781));

        // DB 의 UNIQUE(place_id, name) 규칙이 막아야 한다
        assertThrows(DataIntegrityViolationException.class, () ->
                rooms.saveAndFlush(newRoom(place, "101호", 37.5670, 126.9790, 37.5671, 126.9791)));
    }

    @Test
    void 말이_안_되는_네모는_만들_수_없다() {
        Place place = places.save(new Place("테스트 숙소", owner));
        // 남쪽(37.6)이 북쪽(37.5)보다 크다 → 거절
        assertThrows(IllegalArgumentException.class, () ->
                newRoom(place, "101호", 37.6, 126.9780, 37.5, 126.9781));
    }
}
