package com.mapdashboard.user;

/** 계정 종류. DB 의 users.role 값과 같다 */
public enum Role {
    /** 관리자: 자기 숙소·호실 관리, 초기화, 청소부·알바 계정 관리 */
    ADMIN,
    /** 청소부: 배정된 숙소의 상태 변경만 */
    CLEANER,
    /** 알바: 청소부와 같지만, 초기화하면 계정이 잠긴다 */
    PART_TIMER
}
