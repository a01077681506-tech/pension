package com.mapdashboard.status;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

/**
 * 상태 종류 하나 (예: 🔴 청소 전 / TODO).
 */
@Entity
@Table(name = "status_types")
public class StatusType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30, unique = true)
    private String name;

    @Column(nullable = false, length = 7, columnDefinition = "bpchar(7)")   // CHAR(7) → PostgreSQL 내부 이름은 bpchar
    private String color;

    @Enumerated(EnumType.STRING)   // DB 에 0,1,2 같은 숫자가 아니라 'TODO' 같은 글자로 저장 (순서가 바뀌어도 안전)
    @Column(nullable = false, length = 20)
    private StatusCategory category;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "is_default", nullable = false)
    private boolean defaultStatus;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StatusType() {}

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getColor() { return color; }
    public StatusCategory getCategory() { return category; }
    public int getSortOrder() { return sortOrder; }
    public boolean isDefaultStatus() { return defaultStatus; }

    public boolean isSkip() {
        return category == StatusCategory.SKIP;
    }
}
