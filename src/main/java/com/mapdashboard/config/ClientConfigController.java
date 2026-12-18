package com.mapdashboard.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 브라우저(화면)가 시작할 때 필요한 설정값을 내려주는 API.
 *
 * GET /api/config  →  { "vworldKey": "..." }
 */
@RestController               // 이 클래스는 웹 요청을 받아 JSON 으로 응답한다
@RequestMapping("/api")       // 이 클래스의 모든 주소 앞에 /api 가 붙는다
public class ClientConfigController {

    private final String vworldKey;

    // @Value: 설정 파일(application.properties 등)의 값을 주입받는다
    public ClientConfigController(@Value("${vworld.api-key}") String vworldKey) {
        this.vworldKey = vworldKey;
    }

    @GetMapping("/config")
    public ClientConfig config() {
        return new ClientConfig(vworldKey);
    }

    // record: 값만 담는 간단한 클래스. Spring 이 자동으로 JSON 으로 바꿔준다
    public record ClientConfig(String vworldKey) {}
}
