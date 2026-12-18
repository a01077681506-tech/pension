package com.mapdashboard.place;

import com.mapdashboard.auth.LoginUser;
import com.mapdashboard.common.ApiException;
import com.mapdashboard.live.LiveEvents.RoomChanged;
import com.mapdashboard.live.LiveEvents.RoomDeleted;
import com.mapdashboard.place.PlaceDtos.PlaceRequest;
import com.mapdashboard.place.PlaceDtos.PlaceResponse;
import com.mapdashboard.place.PlaceDtos.RoomRequest;
import com.mapdashboard.place.PlaceDtos.RoomResponse;
import com.mapdashboard.status.StatusType;
import com.mapdashboard.status.StatusTypeRepository;
import com.mapdashboard.user.AppUserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

/**
 * 숙소·호실의 업무 규칙.
 *
 * 모든 메서드는 "누가(me)" 요청했는지 받는다. 접근 가능 여부는 PlaceAccess 가 판단한다.
 *
 * @Transactional: 메서드 하나 = 작업 하나. 중간에 오류가 나면 그 안에서 바꾼 것을 전부 되돌린다.
 *   readOnly = true: 읽기만 하는 메서드 (DB 가 조금 더 효율적으로 처리)
 */
@Service
@Transactional
public class PlaceService {

    static final int PLACE_NAME_MAX = 100;   // DB 의 VARCHAR(100) 과 맞춘다
    static final int ROOM_NAME_MAX = 50;     // DB 의 VARCHAR(50) 과 맞춘다

    private final PlaceRepository places;
    private final RoomRepository rooms;
    private final PlaceAccess access;
    private final StatusTypeRepository statusTypes;
    private final AppUserRepository users;
    private final ApplicationEventPublisher events;   // 실시간 알림용 "일이 생겼다" 방송 (LiveHub 가 받는다)
    private final Clock clock;

    public PlaceService(PlaceRepository places, RoomRepository rooms, PlaceAccess access,
                        StatusTypeRepository statusTypes, AppUserRepository users,
                        ApplicationEventPublisher events, Clock clock) {
        this.events = events;
        this.places = places;
        this.rooms = rooms;
        this.access = access;
        this.statusTypes = statusTypes;
        this.users = users;
        this.clock = clock;
    }

    // ---------------- 숙소 ----------------

    @Transactional(readOnly = true)
    public List<PlaceResponse> listPlaces(LoginUser me) {
        return access.visiblePlaces(me).stream()
                .map(p -> PlaceResponse.of(p, rooms.countByPlaceId(p.getId())))
                .toList();
    }

    /** 숙소의 주인은 팀 대표 관리자 → 같은 팀의 공동 관리자도 함께 본다 */
    public PlaceResponse createPlace(LoginUser me, PlaceRequest request) {
        access.requireAdmin(me);
        String name = cleanName(request.name(), PLACE_NAME_MAX, "숙소");
        // getReferenceById: DB 를 읽지 않고 "번호만 든 대리 객체"를 만든다. 외래키(owner_id)만 채우면 되므로 충분하다
        Place place = places.save(new Place(name, users.getReferenceById(me.teamId())));
        return PlaceResponse.of(place, 0);
    }

    public PlaceResponse renamePlace(LoginUser me, Long placeId, PlaceRequest request) {
        Place place = access.managedPlace(me, placeId);
        place.rename(cleanName(request.name(), PLACE_NAME_MAX, "숙소"));
        // save() 를 안 불러도 된다: 트랜잭션 안에서 꺼낸 엔티티를 바꾸면, 끝날 때 JPA 가 알아서 UPDATE 한다 (변경 감지)
        return PlaceResponse.of(place, rooms.countByPlaceId(placeId));
    }

    public void deletePlace(LoginUser me, Long placeId) {
        Place place = access.managedPlace(me, placeId);
        long count = rooms.countByPlaceId(placeId);
        if (count > 0) {
            // 실수로 숙소를 지워 호실이 통째로 사라지는 사고 방지
            throw ApiException.conflict("호실이 " + count + "개 남아 있어 삭제할 수 없습니다. 호실을 먼저 삭제해 주세요.");
        }
        places.delete(place);
    }

    // ---------------- 호실 ----------------

    @Transactional(readOnly = true)
    public List<RoomResponse> listRooms(LoginUser me, Long placeId) {
        access.viewablePlace(me, placeId);   // 없거나 볼 수 없는 숙소면 404
        return rooms.findByPlaceIdOrderByName(placeId).stream().map(RoomResponse::of).toList();
    }

    public RoomResponse createRoom(LoginUser me, Long placeId, RoomRequest request) {
        Place place = access.managedPlace(me, placeId);
        String name = cleanName(request.name(), ROOM_NAME_MAX, "호실");
        if (rooms.existsByPlaceIdAndName(placeId, name)) {
            throw ApiException.conflict("'" + name + "' 호실이 이미 있습니다.");
        }
        requireBounds(request);
        // 새 호실은 기본 상태(청소 전)로 시작한다
        StatusType initial = statusTypes.findByDefaultStatusTrue()
                .orElseThrow(() -> new IllegalStateException("기본 상태가 설정되어 있지 않습니다."));
        Room room = rooms.save(new Room(place, name,
                request.south(), request.west(), request.north(), request.east(),
                initial, clock.instant()));
        RoomResponse response = RoomResponse.of(room);
        events.publishEvent(RoomChanged.created(response, place.getOwner().getId()));
        return response;
    }

    public RoomResponse updateRoom(LoginUser me, Long roomId, RoomRequest request) {
        Room room = access.managedRoom(me, roomId);
        String name = cleanName(request.name(), ROOM_NAME_MAX, "호실");
        Long placeId = room.getPlace().getId();
        if (rooms.existsByPlaceIdAndNameAndIdNot(placeId, name, roomId)) {
            throw ApiException.conflict("'" + name + "' 호실이 이미 있습니다.");
        }
        requireBounds(request);
        room.rename(name);
        room.moveTo(request.south(), request.west(), request.north(), request.east());
        RoomResponse response = RoomResponse.of(room);
        events.publishEvent(RoomChanged.updated(response, room.getPlace().getOwner().getId()));
        return response;
    }

    public void deleteRoom(LoginUser me, Long roomId) {
        Room room = access.managedRoom(me, roomId);
        events.publishEvent(new RoomDeleted(room.getId(), room.getPlace().getId(), room.getPlace().getOwner().getId()));
        rooms.delete(room);
    }

    // ---------------- 도우미 ----------------

    /** 이름 앞뒤 공백을 지우고, 비었거나 너무 길면 거절한다. */
    private static String cleanName(String raw, int max, String what) {
        String name = raw == null ? "" : raw.strip();
        if (name.isEmpty()) throw ApiException.badRequest(what + " 이름을 입력해 주세요.");
        if (name.length() > max) throw ApiException.badRequest(what + " 이름은 " + max + "자 이하로 입력해 주세요.");
        return name;
    }

    /** 네모 좌표 4개가 다 있는지, 한국 근처 값인지 확인한다. (남<북, 서<동 검사는 Room 이 한다) */
    private static void requireBounds(RoomRequest r) {
        if (r.south() == null || r.west() == null || r.north() == null || r.east() == null) {
            throw ApiException.badRequest("호실 위치(네모 좌표)가 없습니다.");
        }
        boolean inKorea = r.south() >= 33 && r.north() <= 39 && r.west() >= 124 && r.east() <= 132;
        if (!inKorea) throw ApiException.badRequest("호실 위치가 대한민국 범위를 벗어났습니다.");
    }
}
