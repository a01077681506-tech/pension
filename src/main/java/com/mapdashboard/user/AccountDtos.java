package com.mapdashboard.user;

import java.util.List;

/** 계정 관리 API 의 데이터 모양 */
public final class AccountDtos {

    private AccountDtos() {}

    // ----- 화면 → 서버 -----

    /**
     * 만들기·수정.
     *  - username, password: 만들 때만 쓴다 (수정할 때는 무시. 비밀번호는 따로 바꾼다)
     *  - placeIds: 청소부·알바만. 관리자는 팀 숙소를 모두 보므로 무시
     */
    public record AccountRequest(String username, String displayName, Role role, String password, List<Long> placeIds) {}

    /** 관리자가 다른 계정의 비밀번호를 새로 정할 때 */
    public record PasswordRequest(String password) {}

    /** 내 비밀번호 바꾸기: 지금 비밀번호를 한 번 더 확인한다 (자리를 비운 사이 남이 바꾸지 못하게) */
    public record MyPasswordRequest(String currentPassword, String newPassword) {}

    // ----- 서버 → 화면 -----

    /**
     * 비밀번호(해시)는 절대 내보내지 않는다.
     * @param teamRoot 대표 관리자 (앱에서 바꿀 수 없음)
     * @param me       나 자신 (내 비밀번호는 상단 "비밀번호 변경"으로)
     */
    public record AccountResponse(Long id, String username, String displayName, Role role, boolean locked,
                                  List<Long> placeIds, boolean teamRoot, boolean me) {}
}
