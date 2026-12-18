package com.mapdashboard.live;

import com.mapdashboard.auth.LoginUser;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * GET /api/events   실시간 알림 연결 (text/event-stream). 화면은 EventSource 로 연다.
 *
 * 보내는 알림:  room-created / room-updated (호실 정보 전체) · room-deleted ({ id, placeId })
 */
@RestController
@RequestMapping("/api")
public class LiveController {

    private final LiveHub hub;

    public LiveController(LiveHub hub) {
        this.hub = hub;
    }

    @GetMapping(path = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter events(@AuthenticationPrincipal LoginUser me) {
        return hub.subscribe(me);
    }
}
