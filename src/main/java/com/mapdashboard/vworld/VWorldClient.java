package com.mapdashboard.vworld;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * V-World 외부 API 를 호출하는 담당.
 *
 * "외부와 통신하는 코드"를 한 곳에 모아두면,
 * 키·주소가 바뀌거나 다른 지도 API 로 바꿀 때 이 파일만 고치면 된다.
 */
@Component   // Spring 이 이 클래스를 하나 만들어 두고, 필요한 곳에 넣어준다(주입)
public class VWorldClient {

    private final RestClient http;
    private final JsonMapper json;
    private final String apiKey;
    private final String domain;

    public VWorldClient(JsonMapper json,
                        @Value("${vworld.api-key}") String apiKey,
                        @Value("${vworld.domain}") String domain) {
        this.http = RestClient.create("https://api.vworld.kr");
        this.json = json;
        this.apiKey = apiKey;
        this.domain = domain;
    }

    /**
     * 검색 API 호출.
     * @param type     "place"(장소) 또는 "address"(주소)
     * @param category type 이 address 일 때 "road"(도로명) 또는 "parcel"(지번). place 면 null
     * @return 검색 결과 items 배열 (결과 없으면 빈 배열)
     */
    public JsonNode search(String type, String category, String query, int size) {
        String body = http.get()
                .uri(uri -> {
                    uri.path("/req/search")
                       .queryParam("service", "search")
                       .queryParam("request", "search")
                       .queryParam("version", "2.0")
                       .queryParam("crs", "EPSG:4326")      // 위도/경도 좌표계
                       .queryParam("format", "json")
                       .queryParam("size", size)
                       .queryParam("page", 1)
                       .queryParam("type", type)
                       .queryParam("query", query)
                       .queryParam("key", apiKey)
                       .queryParam("domain", domain);
                    if (category != null) uri.queryParam("category", category);
                    return uri.build();
                })
                .retrieve()
                .body(String.class);

        JsonNode response = json.readTree(body).path("response");
        if (!"OK".equals(response.path("status").asString())) {
            // NOT_FOUND(결과 없음) 이나 오류면 빈 결과로 처리
            return json.createArrayNode();
        }
        return response.path("result").path("items");
    }
}
