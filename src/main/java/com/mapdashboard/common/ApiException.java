package com.mapdashboard.common;

import org.springframework.http.HttpStatus;

/**
 * "사용자에게 그대로 보여줘도 되는" 오류.
 * 서비스 코드 어디서든 throw 하면 ApiExceptionHandler 가 받아서 { "message": "..." } 로 응답한다.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }

    // 자주 쓰는 오류를 짧게 만들기 위한 도우미들
    public static ApiException badRequest(String message) { return new ApiException(HttpStatus.BAD_REQUEST, message); } // 400 요청이 잘못됨
    public static ApiException forbidden(String message)  { return new ApiException(HttpStatus.FORBIDDEN, message); }   // 403 권한 없음
    public static ApiException notFound(String message)   { return new ApiException(HttpStatus.NOT_FOUND, message); }   // 404 없음
    public static ApiException conflict(String message)   { return new ApiException(HttpStatus.CONFLICT, message); }    // 409 충돌(중복 등)
}
