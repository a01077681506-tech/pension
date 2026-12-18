package com.mapdashboard.place;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import com.mapdashboard.status.StatusType;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.LocalDate;

/**
 * 호실 (예: 운악채 101호). 관리자가 지도 위에 그린 네모 하나.
 */
@Entity
@Table(name = "rooms")
public class Room {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 여러 호실(Many)이 한 숙소(One)에 속한다. DB 에서는 place_id 칸에 숙소 번호가 들어간다.
    // LAZY: 호실을 읽을 때 숙소 정보까지 매번 같이 읽지 말고, 실제로 필요할 때만 읽어라 (성능)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "place_id", nullable = false)
    private Place place;

    @Column(nullable = false, length = 50)
    private String name;

    // 네모의 위치 (위도·경도)
    @Column(nullable = false) private double south;
    @Column(nullable = false) private double west;
    @Column(nullable = false) private double north;
    @Column(nullable = false) private double east;

    // ----- 청소 상태 -----
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "status_type_id", nullable = false)
    private StatusType statusType;

    /** SKIP 상태(연박 등)의 종료일. 이 날짜가 되면 기본 상태로 자동 복귀. null 이면 무기한 */
    @Column(name = "status_until")
    private LocalDate statusUntil;

    @Column(name = "status_changed_at", nullable = false)
    private Instant statusChangedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Room() {}

    public Room(Place place, String name, double south, double west, double north, double east,
                StatusType initialStatus, Instant now) {
        this.place = place;
        this.name = name;
        moveTo(south, west, north, east);
        changeStatus(initialStatus, null, now);
    }

    public Long getId() { return id; }
    public Place getPlace() { return place; }
    public String getName() { return name; }
    public double getSouth() { return south; }
    public double getWest() { return west; }
    public double getNorth() { return north; }
    public double getEast() { return east; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public StatusType getStatusType() { return statusType; }
    public LocalDate getStatusUntil() { return statusUntil; }
    public Instant getStatusChangedAt() { return statusChangedAt; }

    /**
     * 상태를 바꾼다.
     * @param until SKIP 종류(연박 등)일 때만 넣을 수 있는 종료일. 그 외 종류는 반드시 null
     */
    public void changeStatus(StatusType to, LocalDate until, Instant now) {
        if (until != null && !to.isSkip()) {
            throw new IllegalArgumentException("종료일은 '" + to.getName() + "' 상태에는 넣을 수 없습니다.");
        }
        this.statusType = to;
        this.statusUntil = until;
        this.statusChangedAt = now;
    }

    public void rename(String name) {
        this.name = name;
    }

    /** 네모의 위치·크기를 바꾼다. 말이 안 되는 값이면 저장하기 전에 바로 거절한다. */
    public void moveTo(double south, double west, double north, double east) {
        if (!(south < north && west < east)) {
            throw new IllegalArgumentException("잘못된 호실 범위입니다: 남<북, 서<동 이어야 합니다.");
        }
        this.south = south;
        this.west = west;
        this.north = north;
        this.east = east;
    }
}
