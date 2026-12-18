package com.mapdashboard.search;

/**
 * 화면에 보여줄 검색 결과 한 줄.
 * V-World 의 복잡한 응답을 우리 화면에 필요한 값만 남겨 단순하게 바꾼 것.
 *
 * @param kind     결과 종류: "도로명", "지번", "장소"
 * @param title    굵게 보여줄 제목
 * @param subtitle 아래에 작게 보여줄 설명
 * @param lat      위도 (y)
 * @param lng      경도 (x)
 */
public record SearchResult(String kind, String title, String subtitle, double lat, double lng) {}
