package com.mapdashboard.status;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 연박·작업 제외의 종료일이 되면 "청소 전"으로 자동 복귀시키는 예약 작업.
 *
 * 왜 자정 한 번이 아니라 매시 정각에 도나?
 *  → 자정에 서버가 꺼져 있었거나 재시작 중이었으면 그날 복귀가 빠진다.
 *    매시간 확인하면 늦어도 1시간 안에 따라잡는다. (대상이 없으면 거의 비용이 없다)
 * 그리고 서버가 켜질 때도 한 번 확인한다 (꺼져 있던 동안 밀린 것 처리).
 */
@Component
public class StatusExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(StatusExpiryJob.class);

    private final StatusService statusService;

    public StatusExpiryJob(StatusService statusService) {
        this.statusService = statusService;
    }

    // cron 표현식: 초 분 시 일 월 요일  →  "0 0 * * * *" = 매시 0분 0초
    @Scheduled(cron = "0 0 * * * *", zone = "Asia/Seoul")
    public void hourly() {
        run();
    }

    @EventListener(ApplicationReadyEvent.class)   // 서버 시작이 끝나면 한 번
    public void onStartup() {
        run();
    }

    private void run() {
        int count = statusService.expireDueStatuses();
        if (count > 0) {
            log.info("종료일이 된 호실 {}개를 기본 상태로 되돌렸습니다.", count);
        }
    }
}
