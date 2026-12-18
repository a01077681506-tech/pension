package com.mapdashboard.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 모든 Controller 에서 터진 오류를 한 곳에서 받아, 같은 모양의 응답으로 바꿔준다.
 *
 *   { "message": "같은 이름의 호실이 이미 있습니다." }
 *
 * 화면은 상태코드로 성공/실패를 판단하고, message 를 그대로 사용자에게 보여주면 된다.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    public record ErrorResponse(String message) {}

    // 우리가 일부러 던진 오류 → 정해둔 상태코드와 메시지 그대로
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApi(ApiException e) {
        return ResponseEntity.status(e.getStatus()).body(new ErrorResponse(e.getMessage()));
    }

    // 엔티티 안의 규칙 검사(예: 남<북)에 걸린 경우
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgument(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(new ErrorResponse(e.getMessage()));
    }

    // 요청 JSON 형식이 깨졌거나 숫자 자리에 글자가 온 경우
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(new ErrorResponse("요청 형식이 올바르지 않습니다."));
    }

    // 서비스의 사전 검사를 빠져나갔지만 DB 규칙(UNIQUE, 외래키 등)에 걸린 경우 - 마지막 방어선
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(DataIntegrityViolationException e) {
        log.warn("DB 제약 위반: {}", e.getMostSpecificCause().getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErrorResponse("다른 데이터와 충돌하여 저장하지 못했습니다. 새로고침 후 다시 시도해 주세요."));
    }
}
