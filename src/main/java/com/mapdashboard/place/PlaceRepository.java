package com.mapdashboard.place;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 숙소를 DB 에 저장하고 꺼내는 창구.
 *
 * 인터페이스만 선언하면 Spring Data JPA 가 구현을 자동으로 만들어 준다.
 * 기본 제공: save(), findById(), findAll(), delete(), count() ...
 */
public interface PlaceRepository extends JpaRepository<Place, Long> {

    /** 이 관리자가 운영하는 숙소 (owner.id = ?) */
    List<Place> findByOwnerIdOrderByName(Long ownerId);

    /** 이 청소부·알바가 배정된 숙소 (workers 중에 id = ? 인 사람이 있는 숙소) */
    List<Place> findByWorkersIdOrderByName(Long userId);

    /** 이 숙소에 이 사람이 배정되어 있나 */
    boolean existsByIdAndWorkersId(Long placeId, Long userId);
}
