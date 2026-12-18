package com.mapdashboard.place;

import com.mapdashboard.TestUsers;
import com.mapdashboard.auth.LoginUser;
import com.mapdashboard.common.ApiException;
import com.mapdashboard.place.PlaceDtos.PlaceRequest;
import com.mapdashboard.place.PlaceDtos.PlaceResponse;
import com.mapdashboard.place.PlaceDtos.RoomRequest;
import com.mapdashboard.place.PlaceDtos.RoomResponse;
import com.mapdashboard.user.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 숙소·호실 업무 규칙 테스트. (실제 개발용 DB 사용, 끝나면 되돌림)
 */
@SpringBootTest
@Transactional
class PlaceServiceTest {

    @Autowired PlaceService service;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;

    LoginUser admin;   // 숙소를 만드는 관리자 (로그인한 상태라고 치고)

    @BeforeEach
    void setUp() {
        admin = new LoginUser(TestUsers.admin(users, encoder));
    }

    private static RoomRequest room(String name) {
        return new RoomRequest(name, 37.5660, 126.9780, 37.5661, 126.9781);
    }

    @Test
    void 숙소를_만들고_호실을_추가하면_목록과_개수에_반영된다() {
        PlaceResponse place = service.createPlace(admin, new PlaceRequest("  운악채  "));
        assertEquals("운악채", place.name(), "앞뒤 공백 제거");

        service.createRoom(admin, place.id(), room("101호"));
        service.createRoom(admin, place.id(), room("102호"));

        assertEquals(2, service.listRooms(admin, place.id()).size());
        long count = service.listPlaces(admin).stream()
                .filter(p -> p.id().equals(place.id())).findFirst().orElseThrow().roomCount();
        assertEquals(2, count);
    }

    @Test
    void 같은_이름의_호실은_409() {
        PlaceResponse place = service.createPlace(admin, new PlaceRequest("운악채"));
        service.createRoom(admin, place.id(), room("101호"));

        ApiException e = assertThrows(ApiException.class, () -> service.createRoom(admin, place.id(), room("101호")));
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
    }

    @Test
    void 호실_이름을_자기_이름_그대로_두고_위치만_바꿀_수_있다() {
        PlaceResponse place = service.createPlace(admin, new PlaceRequest("운악채"));
        RoomResponse r = service.createRoom(admin, place.id(), room("101호"));

        RoomResponse moved = service.updateRoom(admin, r.id(),
                new RoomRequest("101호", 37.5670, 126.9790, 37.5671, 126.9791));
        assertEquals(37.5670, moved.south(), 1e-9);
    }

    @Test
    void 호실이_남은_숙소는_삭제할_수_없다() {
        PlaceResponse place = service.createPlace(admin, new PlaceRequest("운악채"));
        RoomResponse r = service.createRoom(admin, place.id(), room("101호"));

        ApiException e = assertThrows(ApiException.class, () -> service.deletePlace(admin, place.id()));
        assertEquals(HttpStatus.CONFLICT, e.getStatus());

        service.deleteRoom(admin, r.id());
        service.deletePlace(admin, place.id());   // 호실을 지우면 삭제 가능
    }

    @Test
    void 빈_이름이나_좌표_누락은_400() {
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> service.createPlace(admin, new PlaceRequest("   "))).getStatus());

        PlaceResponse place = service.createPlace(admin, new PlaceRequest("운악채"));
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () ->
                        service.createRoom(admin, place.id(), new RoomRequest("101호", null, 126.97, 37.57, 126.98))).getStatus());
    }

    @Test
    void 없는_숙소는_404() {
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ApiException.class, () -> service.listRooms(admin, 999_999_999L)).getStatus());
    }
}
