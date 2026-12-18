package com.mapdashboard.user;

import com.mapdashboard.auth.LoginUser;
import com.mapdashboard.common.ApiException;
import com.mapdashboard.live.LiveEvents.AccountDisabled;
import com.mapdashboard.place.Place;
import com.mapdashboard.place.PlaceAccess;
import com.mapdashboard.place.PlaceRepository;
import com.mapdashboard.user.AccountDtos.AccountRequest;
import com.mapdashboard.user.AccountDtos.AccountResponse;
import com.mapdashboard.user.AccountDtos.MyPasswordRequest;
import com.mapdashboard.user.AccountDtos.PasswordRequest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 계정 관리 업무 규칙.
 *  - 관리자는 우리 팀 계정(공동 관리자·청소부·알바)을 만들고 바꾼다. 다른 팀 계정은 404
 *  - 대표 관리자 계정과 내 계정은 여기서 바꿀 수 없다 (대표 = 마스터가 DB 로, 나 = "내 비밀번호 바꾸기"로)
 *  - 비밀번호는 관리자가 정해 준다. 잊어버리면 관리자가 새로 정해 준다
 *  - 숙소 배정은 청소부·알바만, 우리 팀 숙소에만
 */
@Service
@Transactional
public class AccountService {

    static final int USERNAME_MAX = 30;
    static final int DISPLAY_NAME_MAX = 50;      // DB 의 VARCHAR(50)
    static final int PASSWORD_MIN = 4;           // 휴대폰에서 치기 쉽게 (사용자 결정: 지킬 정보가 많지 않음)
    static final int PASSWORD_MAX = 64;          // BCrypt 는 72바이트까지만 읽으므로 넉넉히 아래로
    // 글자(한글·영문)·숫자·점·밑줄·빼기, 2~30자. 공백은 안 됨
    private static final Pattern USERNAME_RULE = Pattern.compile("^[\\p{L}\\p{N}._-]{2," + USERNAME_MAX + "}$");

    private final AppUserRepository users;
    private final PlaceRepository places;
    private final PlaceAccess access;
    private final PasswordEncoder encoder;
    private final ApplicationEventPublisher events;   // 잠그거나 지운 계정의 실시간 연결 끊기 (LiveHub)

    public AccountService(AppUserRepository users, PlaceRepository places, PlaceAccess access, PasswordEncoder encoder,
                          ApplicationEventPublisher events) {
        this.events = events;
        this.users = users;
        this.places = places;
        this.access = access;
        this.encoder = encoder;
    }

    /** 우리 팀 계정 목록: 대표 → 공동 관리자 → 청소부·알바 순 */
    @Transactional(readOnly = true)
    public List<AccountResponse> list(LoginUser me) {
        access.requireAdmin(me);
        List<Place> teamPlaces = places.findByOwnerIdOrderByName(me.teamId());
        List<AppUser> members = new ArrayList<>();
        members.add(users.findById(me.teamId()).orElseThrow());
        List<AppUser> rest = users.findByAdminIdOrderByDisplayNameAscIdAsc(me.teamId());
        rest.stream().filter(u -> u.getRole() == Role.ADMIN).forEach(members::add);
        rest.stream().filter(u -> u.getRole() != Role.ADMIN).forEach(members::add);
        return members.stream().map(u -> toResponse(me, u, teamPlaces)).toList();
    }

    public AccountResponse create(LoginUser me, AccountRequest request) {
        access.requireAdmin(me);
        String username = request.username() == null ? "" : request.username().strip();
        if (!USERNAME_RULE.matcher(username).matches()) {
            throw ApiException.badRequest("아이디는 공백 없이 글자·숫자로 2~" + USERNAME_MAX + "자로 입력해 주세요.");
        }
        if (users.existsByUsername(username)) throw ApiException.conflict("'" + username + "' 아이디는 이미 쓰고 있습니다.");
        if (request.role() == null) throw ApiException.badRequest("역할을 골라 주세요.");

        AppUser account = users.save(AppUser.member(username, encoder.encode(checkPassword(request.password())),
                cleanDisplayName(request.displayName()), request.role(), users.getReferenceById(me.teamId())));
        if (account.getRole() != Role.ADMIN) assign(me, account, request.placeIds());
        return toResponse(me, account, places.findByOwnerIdOrderByName(me.teamId()));
    }

    /** 이름 바꾸기 + (청소부·알바만) 청소부↔알바, 배정 숙소 */
    public AccountResponse update(LoginUser me, Long accountId, AccountRequest request) {
        AppUser account = editableAccount(me, accountId);
        account.rename(cleanDisplayName(request.displayName()));
        if (account.getRole() != Role.ADMIN) {
            if (request.role() == Role.ADMIN || request.role() == null) {
                throw ApiException.badRequest("청소부·알바를 관리자로 바꿀 수는 없습니다. 관리자 계정을 새로 만들어 주세요.");
            }
            account.changeWorkerRole(request.role());
            assign(me, account, request.placeIds());
        }
        return toResponse(me, account, places.findByOwnerIdOrderByName(me.teamId()));
    }

    public AccountResponse lock(LoginUser me, Long accountId) {
        AppUser account = editableAccount(me, accountId);
        account.lock();
        events.publishEvent(new AccountDisabled(account.getId()));
        return toResponse(me, account, places.findByOwnerIdOrderByName(me.teamId()));
    }

    public AccountResponse unlock(LoginUser me, Long accountId) {
        AppUser account = editableAccount(me, accountId);
        account.unlock();
        return toResponse(me, account, places.findByOwnerIdOrderByName(me.teamId()));
    }

    /** 비밀번호를 잊었을 때: 관리자가 새로 정해 준다 */
    public void setPassword(LoginUser me, Long accountId, PasswordRequest request) {
        AppUser account = editableAccount(me, accountId);
        account.changePassword(encoder.encode(checkPassword(request.password())));
    }

    /** 계정 삭제. DB 규칙(V3)으로 배정은 함께 사라지고, 상태 이력에는 이름(changed_by_name)이 남는다 */
    public void delete(LoginUser me, Long accountId) {
        AppUser account = editableAccount(me, accountId);
        events.publishEvent(new AccountDisabled(account.getId()));
        users.deleteDirectly(account.getId());
    }

    /** 내 비밀번호 바꾸기 (누구나) */
    public void changeMyPassword(LoginUser me, MyPasswordRequest request) {
        AppUser user = users.findById(me.id()).orElseThrow(() -> ApiException.notFound("계정을 찾을 수 없습니다."));
        String current = request.currentPassword() == null ? "" : request.currentPassword();
        if (!encoder.matches(current, user.getPasswordHash())) throw ApiException.badRequest("지금 비밀번호가 맞지 않습니다.");
        user.changePassword(encoder.encode(checkPassword(request.newPassword())));
    }

    // ---------------- 도우미 ----------------

    /** 우리 팀 계정 중 바꿀 수 있는 것: 대표 관리자와 나 자신은 빼고 */
    private AppUser editableAccount(LoginUser me, Long accountId) {
        access.requireAdmin(me);
        AppUser account = users.findById(accountId)
                .filter(u -> u.getTeamId().equals(me.teamId()))
                .orElseThrow(() -> ApiException.notFound("계정을 찾을 수 없습니다."));
        if (account.isTeamRoot()) throw ApiException.forbidden("대표 관리자 계정은 바꿀 수 없습니다.");
        if (account.getId().equals(me.id())) throw ApiException.badRequest("내 계정은 위쪽의 '비밀번호 변경'을 이용해 주세요.");
        return account;
    }

    /** 우리 팀 숙소 중 placeIds 에 있는 곳에는 배정하고, 없는 곳에서는 뺀다 */
    private void assign(LoginUser me, AppUser worker, List<Long> placeIds) {
        Set<Long> wanted = placeIds == null ? Set.of() : new HashSet<>(placeIds);
        List<Place> teamPlaces = places.findByOwnerIdOrderByName(me.teamId());
        Set<Long> ours = new HashSet<>(teamPlaces.stream().map(Place::getId).toList());
        if (!ours.containsAll(wanted)) throw ApiException.notFound("숙소를 찾을 수 없습니다.");

        for (Place place : teamPlaces) {
            if (wanted.contains(place.getId())) place.getWorkers().add(worker);
            else place.getWorkers().remove(worker);
        }
    }

    private static AccountResponse toResponse(LoginUser me, AppUser u, List<Place> teamPlaces) {
        List<Long> placeIds = teamPlaces.stream()
                .filter(p -> p.getWorkers().stream().anyMatch(w -> w.getId().equals(u.getId())))
                .map(Place::getId)
                .toList();
        return new AccountResponse(u.getId(), u.getUsername(), u.getDisplayName(), u.getRole(), u.isLocked(),
                placeIds, u.isTeamRoot(), u.getId().equals(me.id()));
    }

    private static String checkPassword(String password) {
        if (password == null || password.length() < PASSWORD_MIN || password.length() > PASSWORD_MAX) {
            throw ApiException.badRequest("비밀번호는 " + PASSWORD_MIN + "~" + PASSWORD_MAX + "자로 정해 주세요.");
        }
        return password;
    }

    private static String cleanDisplayName(String raw) {
        String name = raw == null ? "" : raw.strip();
        if (name.isEmpty()) throw ApiException.badRequest("이름을 입력해 주세요.");
        if (name.length() > DISPLAY_NAME_MAX) throw ApiException.badRequest("이름은 " + DISPLAY_NAME_MAX + "자 이하로 입력해 주세요.");
        return name;
    }
}
