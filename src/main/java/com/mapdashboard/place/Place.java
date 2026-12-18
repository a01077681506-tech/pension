package com.mapdashboard.place;

import com.mapdashboard.user.AppUser;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

/**
 * 숙소 (예: 운악채). places 테이블의 한 줄 = Place 객체 하나.
 */
@Entity                    // "이 클래스는 DB 테이블과 연결된다"
@Table(name = "places")    // 연결할 테이블 이름
public class Place {

    @Id                                                   // 기본키(primary key)
    @GeneratedValue(strategy = GenerationType.IDENTITY)   // 번호는 DB 가 매긴다 (GENERATED ALWAYS AS IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    /** 이 숙소를 운영하는 관리자. LAZY: 숙소를 읽을 때 관리자 정보까지 미리 읽지 않는다 (필요할 때만) */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private AppUser owner;

    /**
     * 이 숙소에 배정된 청소부·알바.
     * @ManyToMany: 숙소 하나에 여러 명, 한 명이 여러 숙소 → 중간 표(place_workers)로 잇는다
     */
    @ManyToMany
    @JoinTable(name = "place_workers",
            joinColumns = @JoinColumn(name = "place_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id"))
    private Set<AppUser> workers = new HashSet<>();

    @CreationTimestamp                                    // 처음 저장할 때 현재 시각 자동 입력
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp                                      // 수정할 때마다 현재 시각 자동 갱신
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    // JPA 가 DB 에서 읽어온 값을 채울 때 쓰는 빈 생성자 (우리 코드에서는 쓰지 않으므로 protected)
    protected Place() {}

    public Place(String name, AppUser owner) {
        this.name = name;
        this.owner = owner;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public AppUser getOwner() { return owner; }
    public Set<AppUser> getWorkers() { return workers; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void rename(String name) {
        this.name = name;
    }
}
