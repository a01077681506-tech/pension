package com.mapdashboard.status;

import com.mapdashboard.auth.LoginUser;
import com.mapdashboard.place.PlaceDtos.RoomResponse;
import com.mapdashboard.status.StatusDtos.HistoryResponse;
import com.mapdashboard.status.StatusDtos.ResetResult;
import com.mapdashboard.status.StatusDtos.StatusChangeRequest;
import com.mapdashboard.status.StatusDtos.StatusTypeResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 청소 상태 API
 *
 *  GET  /api/status-types                 상태 종류 목록 (이름·색·종류)
 *  PUT  /api/rooms/{id}/status            호실 상태 바꾸기   { statusTypeId, until }
 *  POST /api/places/{id}/status-reset     숙소 전체 초기화 (완료·진행 중 → 청소 전)
 *  GET  /api/rooms/{id}/status-history    호실 상태 변경 이력 (최근 50건, 최신순)
 */
@RestController
@RequestMapping("/api")
public class StatusController {

    private final StatusService service;

    public StatusController(StatusService service) {
        this.service = service;
    }

    @GetMapping("/status-types")
    public List<StatusTypeResponse> listStatusTypes() {
        return service.listStatusTypes();
    }

    @PutMapping("/rooms/{roomId}/status")
    public RoomResponse changeStatus(@AuthenticationPrincipal LoginUser me, @PathVariable Long roomId,
                                     @RequestBody StatusChangeRequest request) {
        return service.changeStatus(me, roomId, request);
    }

    // 초기화는 "자원을 새로 만드는" 게 아니라 "동작을 실행"하는 것이라 POST 를 쓴다
    @PostMapping("/places/{placeId}/status-reset")
    public ResetResult reset(@AuthenticationPrincipal LoginUser me, @PathVariable Long placeId) {
        return service.resetPlace(me, placeId);
    }

    @GetMapping("/rooms/{roomId}/status-history")
    public List<HistoryResponse> history(@AuthenticationPrincipal LoginUser me, @PathVariable Long roomId) {
        return service.history(me, roomId);
    }
}
