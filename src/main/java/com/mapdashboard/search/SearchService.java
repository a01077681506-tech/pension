package com.mapdashboard.search;

import com.mapdashboard.vworld.VWorldClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

/**
 * 검색 "업무 규칙" 담당.
 * 도로명 → 지번 → 장소 순서로 찾아서 하나의 목록으로 합친다.
 */
@Service
public class SearchService {

    private static final int SIZE_PER_TYPE = 5;

    private final VWorldClient vworld;

    public SearchService(VWorldClient vworld) {   // 생성자 주입: Spring 이 VWorldClient 를 넣어준다
        this.vworld = vworld;
    }

    public List<SearchResult> search(String query) {
        List<SearchResult> results = new ArrayList<>();

        for (JsonNode item : vworld.search("address", "road", query, SIZE_PER_TYPE)) {
            JsonNode addr = item.path("address");
            results.add(new SearchResult(
                    "도로명",
                    addr.path("road").asString(),
                    joinNonEmpty(addr.path("bldnm").asString(), addr.path("parcel").asString()),
                    item.path("point").path("y").asDouble(),
                    item.path("point").path("x").asDouble()));
        }

        for (JsonNode item : vworld.search("address", "parcel", query, SIZE_PER_TYPE)) {
            JsonNode addr = item.path("address");
            results.add(new SearchResult(
                    "지번",
                    addr.path("parcel").asString(),
                    joinNonEmpty(addr.path("bldnm").asString(), addr.path("road").asString()),
                    item.path("point").path("y").asDouble(),
                    item.path("point").path("x").asDouble()));
        }

        for (JsonNode item : vworld.search("place", null, query, SIZE_PER_TYPE)) {
            JsonNode addr = item.path("address");
            String address = addr.path("road").asString();
            if (address.isBlank()) address = addr.path("parcel").asString();
            results.add(new SearchResult(
                    "장소",
                    item.path("title").asString(),
                    address,
                    item.path("point").path("y").asDouble(),
                    item.path("point").path("x").asDouble()));
        }

        return results;
    }

    private static String joinNonEmpty(String a, String b) {
        if (a.isBlank()) return b;
        if (b.isBlank()) return a;
        return a + " · " + b;
    }
}
