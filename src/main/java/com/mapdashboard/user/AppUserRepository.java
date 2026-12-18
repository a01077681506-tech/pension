package com.mapdashboard.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByUsername(String username);

    boolean existsByUsername(String username);

    /** 이 팀(대표 id)의 공동 관리자·청소부·알바 (대표 본인은 빠짐) */
    List<AppUser> findByAdminIdOrderByDisplayNameAscIdAsc(Long teamId);

    /**
     * 이 팀(대표 id)의 알바를 한꺼번에 잠근다 (숙소를 초기화할 때). 잠근 개수를 돌려준다.
     * @Modifying: 조회가 아니라 UPDATE 라는 표시. 한 줄씩 꺼내 바꾸지 않고 SQL 한 번으로 처리한다
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE AppUser u SET u.locked = true WHERE u.admin.id = :teamId "
            + "AND u.role = com.mapdashboard.user.Role.PART_TIMER AND u.locked = false")
    int lockPartTimersOf(Long teamId);

    /**
     * 이 팀(대표 id)의 청소부·알바를 모두 로그아웃시킨다 (숙소를 초기화할 때. 관리자는 그대로).
     * 세션을 직접 지울 수는 없어서 "이 시각 전에 로그인한 세션은 무효"라고 적어 둔다 → AccountCheckFilter 가 끊는다
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE AppUser u SET u.sessionsRevokedAt = :now WHERE u.admin.id = :teamId "
            + "AND u.role <> com.mapdashboard.user.Role.ADMIN")
    int revokeWorkerSessionsOf(Long teamId, Instant now);

    /**
     * 계정 삭제를 DB 에 바로 맡긴다. DB 규칙(V3)이 나머지를 처리한다:
     *  place_workers(배정) → 함께 삭제 / room_status_history.changed_by → 비움 (changed_by_name 은 남음)
     * (JPA 로 지우면, 이미 읽어 둔 이력 객체가 "지운 계정"을 가리키고 있어서 거절당할 수 있다)
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM AppUser u WHERE u.id = :id")
    int deleteDirectly(Long id);
}
