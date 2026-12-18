package com.mapdashboard.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;
import java.time.ZoneId;

/**
 * 시간 관련 설정.
 *
 * 왜 LocalDate.now() 를 직접 부르지 않고 Clock 을 주입받나?
 *  → 테스트에서 "지금이 12월 20일이라고 치자" 하고 시계를 바꿔 끼울 수 있게 하려고.
 *    (진짜 시계를 쓰면 "날짜가 지나면 자동 복귀" 같은 기능을 테스트하려고 하루를 기다려야 한다)
 */
@Configuration
@EnableScheduling   // @Scheduled(정해진 시각에 자동 실행) 기능 켜기
public class TimeConfig {

    /** 서비스의 기준 시간대: 한국. 서버가 해외(UTC)에 있어도 "오늘"은 한국 날짜로 계산된다 */
    public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    @Bean
    public Clock clock() {
        return Clock.system(ZONE);
    }
}
