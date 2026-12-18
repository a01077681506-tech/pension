package com.mapdashboard.user;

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
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

/**
 * 계정 하나 (users 테이블의 한 줄).
 *
 * 이름이 User 가 아니라 AppUser 인 이유: Spring Security 에도 User 라는 클래스가 있어서 헷갈리지 않게.
 */
@Entity
@Table(name = "users")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "display_name", nullable = false, length = 50)
    private String displayName;

    @Enumerated(EnumType.STRING)          // DB 에 0,1,2 가 아니라 'ADMIN' 같은 글자로 저장
    @Column(nullable = false, length = 20)
    private Role role;

    /**
     * 소속 팀의 대표 관리자. 대표 관리자 본인은 null (V4 참고)
     *  - 공동 관리자·청소부·알바 → 대표를 가리킨다
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "admin_id")
    private AppUser admin;

    @Column(nullable = false)
    private boolean locked;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AppUser() {}

    /** 대표 관리자 계정 (실제로는 마스터가 SQL 로 넣는다. 이 생성자는 테스트용) */
    public static AppUser admin(String username, String passwordHash, String displayName) {
        return new AppUser(username, passwordHash, displayName, Role.ADMIN, null);
    }

    /** 관리자가 앱에서 만드는 계정 (공동 관리자·청소부·알바). teamRoot = 팀의 대표 관리자 */
    public static AppUser member(String username, String passwordHash, String displayName, Role role, AppUser teamRoot) {
        if (teamRoot == null || !teamRoot.isTeamRoot()) throw new IllegalArgumentException("대표 관리자가 필요합니다.");
        return new AppUser(username, passwordHash, displayName, role, teamRoot);
    }

    private AppUser(String username, String passwordHash, String displayName, Role role, AppUser admin) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.role = role;
        this.admin = admin;
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getPasswordHash() { return passwordHash; }
    public String getDisplayName() { return displayName; }
    public Role getRole() { return role; }
    public AppUser getAdmin() { return admin; }
    public boolean isLocked() { return locked; }

    /** 팀 대표 관리자인가 (마스터가 만든 관리자) */
    public boolean isTeamRoot() { return role == Role.ADMIN && admin == null; }

    /** 팀 번호 = 대표 관리자의 id. 숙소 주인·계정 소속을 이 번호로 판단한다 */
    public Long getTeamId() { return admin == null ? id : admin.getId(); }

    public void lock() { this.locked = true; }
    public void unlock() { this.locked = false; }

    public void rename(String displayName) { this.displayName = displayName; }
    public void changePassword(String passwordHash) { this.passwordHash = passwordHash; }

    /** 청소부 ↔ 알바 바꾸기. 관리자로 올리거나 관리자를 내릴 수는 없다 (숙소 배정 방식이 달라서) */
    public void changeWorkerRole(Role role) {
        if (this.role == Role.ADMIN || role == Role.ADMIN) throw new IllegalArgumentException("관리자 역할은 바꿀 수 없습니다.");
        this.role = role;
    }
}
