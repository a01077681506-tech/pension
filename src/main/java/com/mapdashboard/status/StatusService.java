package com.mapdashboard.status;

import com.mapdashboard.auth.LoginUser;
import com.mapdashboard.common.ApiException;
import com.mapdashboard.live.LiveEvents.WorkersLoggedOut;
import com.mapdashboard.live.LiveEvents.RoomChanged;
import com.mapdashboard.place.PlaceDtos.RoomResponse;
import com.mapdashboard.place.PlaceAccess;
import com.mapdashboard.place.Room;
import com.mapdashboard.place.RoomRepository;
import com.mapdashboard.status.RoomStatusHistory.Reason;
import com.mapdashboard.status.StatusDtos.HistoryResponse;
import com.mapdashboard.status.StatusDtos.ResetResult;
import com.mapdashboard.status.StatusDtos.StatusChangeRequest;
import com.mapdashboard.status.StatusDtos.StatusTypeResponse;
import com.mapdashboard.user.AppUser;
import com.mapdashboard.user.AppUserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * 청소 상태의 업무 규칙.
 *
 *  - 상태를 바꿀 때마다 이력(room_status_history)을 한 줄 남긴다
 *  - SKIP(연박 등) 종료일이 되면 기본 상태(청소 전)로 자동 복귀
 *  - 관리자 "초기화": 청소 중·청소 완료 → 청소 전 (연박·작업 제외는 그대로)
 *    + 그 팀의 청소부·알바 모두 로그아웃, 알바 계정은 잠금
 *  - 누가 바꿨는지(changed_by) 함께 기록한다. 자동 복귀는 사람이 없으므로 비워 둔다
 */
@Service
@Transactional
public class StatusService {

    private final StatusTypeRepository statusTypes;
    private final RoomRepository rooms;
    private final PlaceAccess access;
    private final AppUserRepository users;
    private final RoomStatusHistoryRepository history;
    private final ApplicationEventPublisher events;   // 실시간 알림 (LiveHub)
    private final Clock clock;

    public StatusService(StatusTypeRepository statusTypes, RoomRepository rooms, PlaceAccess access,
                         AppUserRepository users, RoomStatusHistoryRepository history,
                         ApplicationEventPublisher events, Clock clock) {
        this.events = events;
        this.statusTypes = statusTypes;
        this.rooms = rooms;
        this.access = access;
        this.users = users;
        this.history = history;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<StatusTypeResponse> listStatusTypes() {
        return statusTypes.findAllByOrderBySortOrderAscIdAsc().stream().map(StatusTypeResponse::of).toList();
    }

    /** 호실 하나의 상태를 바꾼다 (볼 수 있는 숙소의 호실이면 청소부·알바·관리자 누구나) */
    public RoomResponse changeStatus(LoginUser me, Long roomId, StatusChangeRequest request) {
        Room room = access.viewableRoom(me, roomId);
        if (request.statusTypeId() == null) throw ApiException.badRequest("바꿀 상태를 골라 주세요.");
        StatusType to = statusTypes.findById(request.statusTypeId())
                .orElseThrow(() -> ApiException.badRequest("없는 상태입니다."));

        LocalDate until = request.until();
        if (until != null) {
            if (!to.isSkip()) throw ApiException.badRequest("'" + to.getName() + "' 상태에는 종료일을 넣을 수 없습니다.");
            if (!until.isAfter(today())) throw ApiException.badRequest("종료일은 내일 이후 날짜로 골라 주세요.");
        }

        // 이미 같은 상태·같은 종료일이면 아무것도 하지 않는다 (같은 버튼을 두 번 눌러도 이력이 쌓이지 않게)
        boolean same = room.getStatusType().getId().equals(to.getId()) && Objects.equals(room.getStatusUntil(), until);
        if (!same) {
            apply(room, to, until, Reason.MANUAL, me);
        }
        return RoomResponse.of(room);
    }

    /**
     * 숙소 전체 초기화: 청소 중·완료 → 기본 상태. SKIP(연박·작업 제외)과 이미 TODO 인 호실은 그대로.
     * 하루 일이 끝났다는 뜻이므로
     *  - 그 팀의 청소부·알바를 모두 로그아웃시킨다 (관리자는 그대로. 청소부는 다시 로그인하면 된다)
     *  - 알바 계정은 잠근다 (관리자가 다시 풀어 준다)
     */
    public ResetResult resetPlace(LoginUser me, Long placeId) {
        access.managedPlace(me, placeId);   // 관리자 + 내 숙소만
        StatusType defaultStatus = defaultStatus();
        int changed = 0;
        for (Room room : rooms.findByPlaceIdOrderByName(placeId)) {
            StatusCategory c = room.getStatusType().getCategory();
            if (c == StatusCategory.IN_PROGRESS || c == StatusCategory.DONE) {
                apply(room, defaultStatus, null, Reason.RESET, me);
                changed++;
            }
        }
        int locked = users.lockPartTimersOf(me.teamId());              // 우리 팀의 알바 전부
        users.revokeWorkerSessionsOf(me.teamId(), clock.instant());     // 우리 팀의 청소부·알바 로그아웃
        events.publishEvent(new WorkersLoggedOut(me.teamId()));         // 열려 있던 실시간 연결도 끊는다
        return new ResetResult(changed, locked);
    }

    /** 종료일이 된(지난) SKIP 호실을 기본 상태로 되돌린다. StatusExpiryJob 이 주기적으로 부른다 */
    public int expireDueStatuses() {
        StatusType defaultStatus = defaultStatus();
        List<Room> due = rooms.findByStatusUntilLessThanEqual(today());
        for (Room room : due) {
            apply(room, defaultStatus, null, Reason.AUTO_EXPIRE, null);   // 사람 없음
        }
        return due.size();
    }

    @Transactional(readOnly = true)
    public List<HistoryResponse> history(LoginUser me, Long roomId) {
        access.viewableRoom(me, roomId);
        return history.findTop50ByRoomIdOrderByChangedAtDescIdDesc(roomId).stream().map(HistoryResponse::of).toList();
    }

    // ---------------- 도우미 ----------------

    /** 상태 변경 + 이력 기록을 항상 "함께" 한다 (한쪽만 되는 일이 없도록 한 곳에 모음) */
    private void apply(Room room, StatusType to, LocalDate until, Reason reason, LoginUser by) {
        Instant now = clock.instant();
        StatusType from = room.getStatusType();
        room.changeStatus(to, until, now);
        AppUser user = by == null ? null : users.getReferenceById(by.id());
        String name = by == null ? null : by.displayName();
        history.save(new RoomStatusHistory(room, from, to, until, reason, now, user, name));
        // 상태가 바뀌는 길은 여기 하나뿐 → 직접 변경·초기화·자동 복귀 모두 실시간으로 알려진다
        events.publishEvent(RoomChanged.updated(RoomResponse.of(room), room.getPlace().getOwner().getId()));
    }

    private StatusType defaultStatus() {
        return statusTypes.findByDefaultStatusTrue()
                .orElseThrow(() -> new IllegalStateException("기본 상태가 설정되어 있지 않습니다."));
    }

    private LocalDate today() {
        return LocalDate.now(clock);   // 주입받은 시계 기준 "오늘" (한국 날짜)
    }
}
