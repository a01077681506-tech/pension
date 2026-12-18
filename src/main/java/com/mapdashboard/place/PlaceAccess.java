package com.mapdashboard.place;

import com.mapdashboard.auth.LoginUser;
import com.mapdashboard.common.ApiException;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * "이 사람이 이 숙소·호실에 손댈 수 있나?"를 판단하는 문지기. 규칙을 여기 한 곳에만 둔다.
 *
 *  - 볼 수 있음(view)   : 관리자 = 우리 팀 숙소 (주인 = 팀 대표) / 청소부·알바 = 내가 배정된 숙소
 *  - 관리할 수 있음(manage): 관리자 + 우리 팀 숙소 (호실 그리기·수정·삭제, 숙소 이름·삭제, 초기화)
 *
 * 남의 숙소는 403(권한 없음)이 아니라 404(없음)로 답한다.
 *  → "그 번호의 숙소가 존재한다"는 사실 자체도 알려 주지 않기 위해서.
 */
@Component
public class PlaceAccess {

    private final PlaceRepository places;
    private final RoomRepository rooms;

    public PlaceAccess(PlaceRepository places, RoomRepository rooms) {
        this.places = places;
        this.rooms = rooms;
    }

    /** 이 사람에게 보이는 숙소 목록 (이름순) */
    public List<Place> visiblePlaces(LoginUser me) {
        return me.isAdmin()
                ? places.findByOwnerIdOrderByName(me.teamId())
                : places.findByWorkersIdOrderByName(me.id());
    }

    public Place viewablePlace(LoginUser me, Long placeId) {
        Place place = places.findById(placeId).orElseThrow(PlaceAccess::placeNotFound);
        if (!canView(me, place)) throw placeNotFound();
        return place;
    }

    public Place managedPlace(LoginUser me, Long placeId) {
        requireAdmin(me);
        return viewablePlace(me, placeId);   // 관리자에게 "볼 수 있음" = "우리 팀 숙소" 이므로 같은 검사로 충분
    }

    public Room viewableRoom(LoginUser me, Long roomId) {
        Room room = rooms.findById(roomId).orElseThrow(PlaceAccess::roomNotFound);
        if (!canView(me, room.getPlace())) throw roomNotFound();
        return room;
    }

    public Room managedRoom(LoginUser me, Long roomId) {
        requireAdmin(me);
        return viewableRoom(me, roomId);
    }

    public void requireAdmin(LoginUser me) {
        // SecurityConfig 의 주소 규칙에서 이미 막지만, 서비스에서도 한 번 더 막는다 (이중 잠금)
        if (!me.isAdmin()) throw ApiException.forbidden("관리자만 할 수 있습니다.");
    }

    private boolean canView(LoginUser me, Place place) {
        return me.isAdmin()
                ? place.getOwner().getId().equals(me.teamId())
                : places.existsByIdAndWorkersId(place.getId(), me.id());
    }

    private static ApiException placeNotFound() { return ApiException.notFound("숙소를 찾을 수 없습니다."); }
    private static ApiException roomNotFound()  { return ApiException.notFound("호실을 찾을 수 없습니다."); }
}
