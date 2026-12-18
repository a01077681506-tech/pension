package com.mapdashboard.status;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StatusTypeRepository extends JpaRepository<StatusType, Long> {

    List<StatusType> findAllByOrderBySortOrderAscIdAsc();

    // 기본 상태 (새 호실·초기화·자동복귀 때 쓰는 상태). DB 규칙상 딱 하나
    Optional<StatusType> findByDefaultStatusTrue();
}
