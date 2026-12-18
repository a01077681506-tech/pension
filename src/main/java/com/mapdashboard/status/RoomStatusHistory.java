package com.mapdashboard.status;

import com.mapdashboard.place.Room;
import com.mapdashboard.user.AppUser;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;

/**
 * 상태 변경 기록 한 줄. 한 번 쓰면 바꾸지 않는다 (그래서 setter 가 없다).
 */
@Entity
@Table(name = "room_status_history")
public class RoomStatusHistory {

    /** 왜 상태가 바뀌었나 */
    public enum Reason { MANUAL, AUTO_EXPIRE, RESET }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    private Room room;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "from_status_id")
    private StatusType fromStatus;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "to_status_id", nullable = false)
    private StatusType toStatus;

    @Column(name = "status_until")
    private LocalDate statusUntil;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Reason reason;

    @Column(name = "changed_at", nullable = false)
    private Instant changedAt;

    /** 누가 바꿨나. 자동 복귀(AUTO_EXPIRE)는 사람이 없어서 null */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "changed_by")
    private AppUser changedBy;

    /** 바꾼 사람의 그때 이름. 계정을 지워도(changed_by → null) 누가 했는지 남는다 */
    @Column(name = "changed_by_name", length = 50)
    private String changedByName;

    protected RoomStatusHistory() {}

    public RoomStatusHistory(Room room, StatusType fromStatus, StatusType toStatus,
                             LocalDate statusUntil, Reason reason, Instant changedAt,
                             AppUser changedBy, String changedByName) {
        this.room = room;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.statusUntil = statusUntil;
        this.reason = reason;
        this.changedAt = changedAt;
        this.changedBy = changedBy;
        this.changedByName = changedByName;
    }

    public Long getId() { return id; }
    public StatusType getFromStatus() { return fromStatus; }
    public StatusType getToStatus() { return toStatus; }
    public LocalDate getStatusUntil() { return statusUntil; }
    public Reason getReason() { return reason; }
    public Instant getChangedAt() { return changedAt; }
    public String getChangedByName() { return changedByName; }
}
