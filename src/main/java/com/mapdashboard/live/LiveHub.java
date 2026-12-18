package com.mapdashboard.live;

import com.mapdashboard.auth.LoginUser;
import com.mapdashboard.live.LiveEvents.AccountDisabled;
import com.mapdashboard.live.LiveEvents.PartTimersLocked;
import com.mapdashboard.live.LiveEvents.RoomChanged;
import com.mapdashboard.live.LiveEvents.RoomDeleted;
import com.mapdashboard.place.PlaceRepository;
import com.mapdashboard.user.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * 실시간 알림 중계소 (SSE: Server-Sent Events).
 *
 * 화면마다 서버와 연결 하나를 열어 두고(구독), 일이 생기면 서버가 그 연결로 바로 밀어 보낸다.
 * 화면이 몇 초마다 "바뀐 거 있어요?" 하고 묻는 방식(폴링)보다 빠르고 서버 부담도 적다.
 *
 * 누구에게 보내나: 그 숙소를 볼 수 있는 사람만 (PlaceAccess 와 같은 규칙)
 *   - 같은 팀 관리자 / 그 숙소에 배정된 청소부·알바
 */
@Component
public class LiveHub {

    private static final Logger log = LoggerFactory.getLogger(LiveHub.class);
    static final long TIMEOUT_MS = 30 * 60 * 1000L;   // 30분마다 연결을 새로 맺는다 (브라우저가 자동으로 다시 연결)

    /** 연결 하나 = 화면(브라우저 탭) 하나 */
    record Subscriber(SseEmitter emitter, Long userId, Long teamId, Role role) {}

    // 여러 요청(스레드)이 동시에 넣고 빼므로, 동시에 써도 안전한 목록을 쓴다
    private final List<Subscriber> subscribers = new CopyOnWriteArrayList<>();
    private final PlaceRepository places;

    public LiveHub(PlaceRepository places) {
        this.places = places;
    }

    public SseEmitter subscribe(LoginUser me) {
        SseEmitter emitter = new SseEmitter(TIMEOUT_MS);
        Subscriber s = new Subscriber(emitter, me.id(), me.teamId(), me.role());
        subscribers.add(s);
        emitter.onCompletion(() -> subscribers.remove(s));
        emitter.onTimeout(() -> { subscribers.remove(s); emitter.complete(); });
        emitter.onError(e -> subscribers.remove(s));
        // 첫 인사: 바로 한 번 보내야 브라우저가 "연결됐다(open)"를 알 수 있다
        send(s, SseEmitter.event().name("hello").data("ok"));
        return emitter;
    }

    int subscriberCount() {
        return subscribers.size();
    }

    // ---------------- 서비스가 알린 일 → 화면으로 ----------------
    // @TransactionalEventListener: DB 저장이 성공적으로 끝난 "뒤에" 실행된다 (실패해서 되돌려지면 실행 안 됨)

    @TransactionalEventListener
    public void on(RoomChanged e) {
        broadcast(e.room().placeId(), e.ownerId(), "room-" + e.kind(), e.room());
    }

    @TransactionalEventListener
    public void on(RoomDeleted e) {
        broadcast(e.placeId(), e.ownerId(), "room-deleted", e);
    }

    @TransactionalEventListener
    public void on(AccountDisabled e) {
        disconnect(s -> s.userId().equals(e.userId()));
    }

    @TransactionalEventListener
    public void on(PartTimersLocked e) {
        disconnect(s -> s.teamId().equals(e.teamId()) && s.role() == Role.PART_TIMER);
    }

    /** 25초마다 빈 신호를 보낸다: 중간 장비가 "조용한 연결"을 끊지 않게 + 이미 끊긴 연결을 찾아 치우기 */
    @Scheduled(fixedRate = 25_000)
    public void heartbeat() {
        for (Subscriber s : subscribers) send(s, SseEmitter.event().comment("ping"));
    }

    // ---------------- 도우미 ----------------

    /** 이 사람이 이 숙소의 소식을 받아도 되나 */
    boolean canReceive(Long userId, Long teamId, Role role, Long placeId, Long ownerId) {
        if (!teamId.equals(ownerId)) return false;                       // 다른 팀
        return role == Role.ADMIN || places.existsByIdAndWorkersId(placeId, userId);   // 관리자 또는 배정된 사람
    }

    private void broadcast(Long placeId, Long ownerId, String name, Object data) {
        for (Subscriber s : subscribers) {
            if (canReceive(s.userId(), s.teamId(), s.role(), placeId, ownerId)) {
                send(s, SseEmitter.event().name(name).data(data, MediaType.APPLICATION_JSON));
            }
        }
    }

    private void disconnect(Predicate<Subscriber> who) {
        for (Subscriber s : subscribers) {
            if (who.test(s)) {
                subscribers.remove(s);
                s.emitter().complete();   // 브라우저가 다시 연결하려 하면 401 → 로그인 화면으로
            }
        }
    }

    private void send(Subscriber s, SseEmitter.SseEventBuilder event) {
        try {
            s.emitter().send(event);
        } catch (Exception e) {
            // 탭을 닫았거나 네트워크가 끊긴 연결. 목록에서 빼고 넘어간다 (다른 사람에게 보내는 데 영향 없게)
            log.debug("끊긴 실시간 연결 정리: user={}", s.userId());
            subscribers.remove(s);
        }
    }
}
