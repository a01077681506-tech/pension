package com.mapdashboard.status;

import java.time.Instant;
import java.time.LocalDate;

/** 상태 API 로 주고받는 데이터 모양 */
public final class StatusDtos {

    private StatusDtos() {}

    // ----- 화면 → 서버 -----

    /** 호실 상태 바꾸기. until 은 SKIP 종류(연박 등)일 때만, 없으면 무기한 */
    public record StatusChangeRequest(Long statusTypeId, LocalDate until) {}

    // ----- 서버 → 화면 -----

    public record StatusTypeResponse(Long id, String name, String color, StatusCategory category,
                                     int sortOrder, boolean isDefault) {
        static StatusTypeResponse of(StatusType t) {
            return new StatusTypeResponse(t.getId(), t.getName(), t.getColor(), t.getCategory(),
                    t.getSortOrder(), t.isDefaultStatus());
        }
    }

    /** @param changed 청소 전으로 돌린 호실 수  @param lockedPartTimers 이번에 잠근 알바 계정 수 */
    public record ResetResult(int changed, int lockedPartTimers) {}

    public record HistoryResponse(Long id, Long fromStatusId, Long toStatusId, LocalDate until,
                                  RoomStatusHistory.Reason reason, Instant changedAt, String changedByName) {
        static HistoryResponse of(RoomStatusHistory h) {
            return new HistoryResponse(h.getId(),
                    h.getFromStatus() == null ? null : h.getFromStatus().getId(),
                    h.getToStatus().getId(), h.getStatusUntil(), h.getReason(), h.getChangedAt(),
                    h.getChangedByName());
        }
    }
}
