package com.mapdashboard.place;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

/**
 * 호실을 DB 에 저장하고 꺼내는 창구.
 */
public interface RoomRepository extends JpaRepository<Room, Long> {

    // 메서드 이름만 규칙대로 지으면 Spring 이 SQL 을 알아서 만들어 준다:
    //   findBy + PlaceId + OrderBy + Name  →  SELECT * FROM rooms WHERE place_id = ? ORDER BY name
    List<Room> findByPlaceIdOrderByName(Long placeId);

    long countByPlaceId(Long placeId);

    // 같은 숙소에 이 이름의 호실이 이미 있는지
    boolean existsByPlaceIdAndName(Long placeId, String name);

    // 같은 숙소에 이 이름의 "다른" 호실이 있는지 (이름 변경할 때: 자기 자신은 빼고 검사)
    boolean existsByPlaceIdAndNameAndIdNot(Long placeId, String name, Long id);

    // 종료일이 오늘이거나 이미 지난 호실 (자동 복귀 대상)
    List<Room> findByStatusUntilLessThanEqual(LocalDate today);
}
