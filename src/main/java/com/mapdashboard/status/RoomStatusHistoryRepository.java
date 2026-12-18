package com.mapdashboard.status;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RoomStatusHistoryRepository extends JpaRepository<RoomStatusHistory, Long> {

    List<RoomStatusHistory> findByRoomIdOrderByChangedAtDescIdDesc(Long roomId);

    /** 최근 50건만 (화면의 이력 팝업용. 이력은 계속 쌓이므로 전부 보내지 않는다) */
    List<RoomStatusHistory> findTop50ByRoomIdOrderByChangedAtDescIdDesc(Long roomId);
}
