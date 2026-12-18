package com.mapdashboard.place;

import java.time.Instant;
import java.time.LocalDate;

/**
 * API 로 주고받는 데이터 모양 (DTO: Data Transfer Object).
 *
 * 왜 엔티티(Place, Room)를 그대로 내보내지 않나?
 *  - 엔티티는 DB 구조라서, 그대로 내보내면 DB 를 바꿀 때마다 API 모양도 바뀌어 화면이 깨진다
 *  - 내보내면 안 되는 칸(나중에 생길 내부 정보)이 실수로 나갈 수 있다
 *  → 화면과의 "약속"은 DTO 로 따로 정해둔다
 */
public final class PlaceDtos {

    private PlaceDtos() {}

    // ----- 화면 → 서버 (요청) -----
    public record PlaceRequest(String name) {}

    public record RoomRequest(String name, Double south, Double west, Double north, Double east) {}

    // ----- 서버 → 화면 (응답) -----
    public record PlaceResponse(Long id, String name, long roomCount) {
        static PlaceResponse of(Place place, long roomCount) {
            return new PlaceResponse(place.getId(), place.getName(), roomCount);
        }
    }

    /**
     * @param statusTypeId    지금 상태 (status_types 의 번호. 이름·색은 화면이 상태 목록에서 찾아 쓴다)
     * @param statusUntil     SKIP 상태의 종료일 (예: "2026-12-18"). 없으면 null
     * @param statusChangedAt 상태가 마지막으로 바뀐 시각
     */
    public record RoomResponse(Long id, Long placeId, String name,
                               double south, double west, double north, double east,
                               Long statusTypeId, LocalDate statusUntil, Instant statusChangedAt) {
        public static RoomResponse of(Room room) {
            return new RoomResponse(room.getId(), room.getPlace().getId(), room.getName(),
                    room.getSouth(), room.getWest(), room.getNorth(), room.getEast(),
                    room.getStatusType().getId(), room.getStatusUntil(), room.getStatusChangedAt());
        }
    }
}
