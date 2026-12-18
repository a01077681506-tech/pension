package com.mapdashboard.user;

import com.mapdashboard.auth.LoginUser;
import com.mapdashboard.user.AccountDtos.AccountRequest;
import com.mapdashboard.user.AccountDtos.AccountResponse;
import com.mapdashboard.user.AccountDtos.MyPasswordRequest;
import com.mapdashboard.user.AccountDtos.PasswordRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 계정 API
 *
 *  관리자 전용 (우리 팀 계정)
 *   GET    /api/accounts                 목록
 *   POST   /api/accounts                 만들기 (관리자가 비밀번호를 정한다)
 *   PUT    /api/accounts/{id}            이름·역할(청소부↔알바)·배정 숙소 바꾸기
 *   POST   /api/accounts/{id}/lock       잠그기
 *   POST   /api/accounts/{id}/unlock     잠금 풀기
 *   PUT    /api/accounts/{id}/password   비밀번호 새로 정해 주기
 *   DELETE /api/accounts/{id}            삭제
 *
 *  누구나
 *   PUT    /api/me/password              내 비밀번호 바꾸기 { currentPassword, newPassword }
 */
@RestController
@RequestMapping("/api")
public class AccountController {

    private final AccountService service;

    public AccountController(AccountService service) {
        this.service = service;
    }

    @GetMapping("/accounts")
    public List<AccountResponse> list(@AuthenticationPrincipal LoginUser me) {
        return service.list(me);
    }

    @PostMapping("/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountResponse create(@AuthenticationPrincipal LoginUser me, @RequestBody AccountRequest request) {
        return service.create(me, request);
    }

    @PutMapping("/accounts/{id}")
    public AccountResponse update(@AuthenticationPrincipal LoginUser me, @PathVariable Long id, @RequestBody AccountRequest request) {
        return service.update(me, id, request);
    }

    @PostMapping("/accounts/{id}/lock")
    public AccountResponse lock(@AuthenticationPrincipal LoginUser me, @PathVariable Long id) {
        return service.lock(me, id);
    }

    @PostMapping("/accounts/{id}/unlock")
    public AccountResponse unlock(@AuthenticationPrincipal LoginUser me, @PathVariable Long id) {
        return service.unlock(me, id);
    }

    @PutMapping("/accounts/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setPassword(@AuthenticationPrincipal LoginUser me, @PathVariable Long id, @RequestBody PasswordRequest request) {
        service.setPassword(me, id, request);
    }

    @DeleteMapping("/accounts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal LoginUser me, @PathVariable Long id) {
        service.delete(me, id);
    }

    @PutMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeMyPassword(@AuthenticationPrincipal LoginUser me, @RequestBody MyPasswordRequest request) {
        service.changeMyPassword(me, request);
    }
}
