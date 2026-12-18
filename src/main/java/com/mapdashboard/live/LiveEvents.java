package com.mapdashboard.live;

import com.mapdashboard.place.PlaceDtos.RoomResponse;

/**
 * 실시간으로 알릴 "일"들. 서비스가 만들어 던지면(publish) LiveHub 가 받아서 화면들에 보낸다.
 *
 * 서비스가 화면 연결(LiveHub)을 직접 부르지 않고 "일이 생겼다"고만 알리는 이유:
 *  - DB 저장이 성공(commit)한 뒤에만 보내야 한다. 저장이 실패해 되돌려졌는데 화면에는 바뀐 것처럼 보이면 안 되므로
 *  - 서비스는 업무 규칙에만 집중하고, "누구에게 어떻게 보낼지"는 LiveHub 가 맡는다
 */
public final class LiveEvents {

    private LiveEvents() {}

    /** 호실이 생겼거나(created) 바뀌었다(updated: 상태·이름·위치). ownerId = 숙소 주인(팀 대표) */
    public record RoomChanged(String kind, RoomResponse room, Long ownerId) {
        public static RoomChanged created(RoomResponse room, Long ownerId) { return new RoomChanged("created", room, ownerId); }
        public static RoomChanged updated(RoomResponse room, Long ownerId) { return new RoomChanged("updated", room, ownerId); }
    }

    /** 호실이 지워졌다 */
    public record RoomDeleted(Long id, Long placeId, Long ownerId) {}

    /** 이 계정이 잠기거나 지워졌다 → 연결을 끊는다 */
    public record AccountDisabled(Long userId) {}

    /** 이 팀의 청소부·알바가 모두 로그아웃됐다 (초기화) → 그들의 연결을 끊는다. 관리자는 그대로 */
    public record WorkersLoggedOut(Long teamId) {}
}
