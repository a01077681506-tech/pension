# 청소 현황 지도 (MapDashboard)

관리자가 지도(위성사진) 위에 네모를 그려 **호실**로 등록하고, 청소부가 호실별 **청소 상태**를 바꾸는 모바일 우선 웹앱.
구조: **숙소(places, 예: 운악채) → 호실(rooms, 예: 101호)**. 관리자 한 명이 숙소 여러 곳을 운영할 수 있음.

**작업을 시작하기 전에 `docs/PROGRESS.md`를 읽을 것.** 지금 어느 단계인지, 다음 할 일과 아직 정하지 않은 결정이 적혀 있다.

## 작업 방식 (사용자 요청)
- **한국어**로 대화한다.
- 사용자는 이런 앱을 처음 만든다. **왜 그렇게 하는지 설명하면서**, **한 번에 한 단계씩 천천히** 진행한다.
- 단계를 끝낼 때마다: 테스트로 확인 → 결과 표 → "이번에 배울 점" → 다음 단계 예고 → 사용자 확인을 기다린다.
- 단계를 끝내면 `docs/PROGRESS.md`를 갱신한다.
- **가볍게** 유지한다. 지도는 배경(그림판) 용도로만 쓰고, 외부 공간 데이터 조회(필지·건물)는 쓰지 않는다. 사용자가 둘 다 시도해 보고 뺐다.
- UI 다듬기는 나중으로 미룬다. 실제 사용자 피드백을 받아서 고칠 예정이다.
- Git: 2026-12-18 시작. GitHub `a01077681506-tech/pension` (`main`). **커밋·푸시는 사용자가 요청할 때만.** 커밋 메시지는 한국어로

## 기술 스택
- Spring Boot **4.2** / Java 21 / Gradle (`./gradlew`)
- PostgreSQL 17 (Docker, `docker-compose.yml`). PostGIS는 쓰지 않는다. 네모 = 숫자 4개(south, west, north, east)
- JPA + **Flyway** (`src/main/resources/db/migration/V*.sql`)
- 화면(지금): 순수 HTML/CSS/JS (`src/main/resources/static/`). Leaflet 1.9.4, Leaflet-Geoman 2.17.0 (CDN)
- 화면(옮기는 중): **React 19 + Vite** (`frontend/`). Node.js LTS 설치됨(`C:\Program Files\nodejs\`)
  - `npm run build` → `src/main/resources/static/react/`(Git 에 안 올림) → http://localhost:8080/react/
  - `npm run dev` → http://localhost:5173/react/ (`/api`는 8080 으로 전달). 다 옮기면 `/react/` 대신 `/`로 바꾸고 옛 화면을 지운다
  - 터미널에서 `node`가 안 잡히면 창을 새로 열거나 Bash 에서 `export PATH="/c/Program Files/nodejs:$PATH"`
- 배경지도·주소 검색: V-World (키는 `application-local.properties`)

## 실행
새 PC 에서 처음 켤 때(설치·비밀값 파일·DB 옮기기)는 `docs/SETUP.md`.
```
docker compose up -d        # DB (Rancher Desktop 이 켜져 있어야 함, 엔진 = dockerd/moby)
./gradlew bootRun           # http://localhost:8080
./gradlew test              # DB 가 켜져 있어야 통과
```

## 코드 구조
```
com.mapdashboard
├─ config/   ClientConfigController(/api/config), TimeConfig(Clock 빈, Asia/Seoul, @EnableScheduling)
├─ auth/     SecurityConfig(세션 로그인·CSRF·401/403 JSON), LoginUser(세션에 든 "로그인한 사람", loginAt), LoginAttemptService(5번 틀리면 잠금·관리자는 10분),
│            LoginUserDetailsService, AuthController(/api/me, /api/csrf), AccountCheckFilter(요청마다 잠김·삭제·초기화 로그아웃(sessions_revoked_at) 확인 → 세션 끊기). 로그인·로그아웃 = /api/login, /api/logout
├─ user/     AppUser(users 표), Role(ADMIN/CLEANER/PART_TIMER), AppUserRepository,
│            AccountService·AccountController(/api/accounts: 팀 계정 관리, /api/me/password: 내 비밀번호)
├─ common/   ApiException(400/404/409) + ApiExceptionHandler → { "message": "한국어 메시지" }
├─ search/   주소·장소 검색 (/api/search → V-World)
├─ vworld/   VWorldClient (외부 API 호출은 여기에만)
├─ place/    Place(owner, workers), Room, PlaceAccess(누가 어느 숙소·호실에 접근하나), PlaceService, PlaceController
├─ live/     LiveHub(SSE 연결 목록·누구에게 보낼지), LiveEvents(서비스가 publish), LiveController(/api/events)
└─ status/   StatusType(category: TODO/IN_PROGRESS/DONE/SKIP), RoomStatusHistory,
             StatusService, StatusController, StatusExpiryJob (매시 정각 + 서버 시작 시)
static/  index.html, login.html, css/app.css, js/app.js (api() 도우미 하나로 모든 서버 요청. CSRF 헤더·401→로그인 화면 이동도 여기서)
```
계층: Controller(창구) → Service(업무 규칙, @Transactional) → Repository. API 응답은 엔티티가 아니라 DTO(`*Dtos.java`)로 보낸다.

## 규칙과 주의점
- **Flyway: 이미 적용된 V 파일은 절대 수정하지 않는다.** 바꿀 게 있으면 새 버전 파일을 추가한다. `ddl-auto=validate`
- 비밀값은 코드에 쓰지 않는다: `.env`(DB 비밀번호, Docker와 Spring이 함께 읽음), `application-local.properties`(V-World 키). 둘 다 `.gitignore`에 있다.
- 상태 동작은 **이름이 아니라 category로** 판단한다 (이름·색은 관리자가 바꿀 수 있음).
- 상태 변경은 `StatusService.apply()`를 거쳐서 항상 이력과 함께 기록한다(실시간 알림도 여기서 나간다).
- 화면에 실시간으로 알릴 변경은 서비스에서 `ApplicationEventPublisher`로 `LiveEvents.*`를 publish 한다. LiveHub 는 `@TransactionalEventListener`라 commit 뒤에만 보낸다. 자기 변경의 알림이 서버 응답보다 먼저 올 수 있으니 화면은 중복을 막는다(`removeRoomFromMap`, pm:create 중복 검사).
- "오늘"은 주입한 `Clock`(한국 시간)으로 계산한다. JS에서 날짜를 만들 때 `toISOString()`(UTC)을 쓰지 않는다.
- 화면에서 외부·사용자 문자열은 `textContent` 또는 `escapeHtml()`로 넣는다 (XSS 방지).
- 저장에 실패하면 화면도 원래대로 되돌린다 (저장된 것처럼 보이는 착각 방지).
- Jackson 3(`tools.jackson.*`): `asText()`가 아니라 `asString()`을 쓴다.
- 현재 사용자는 Controller에서 `@AuthenticationPrincipal LoginUser me`로 받아 서비스에 넘긴다.
- **팀** = 대표 관리자 한 명(admin_id 없음)과 그가 속한 계정들(admin_id = 대표). 숙소 주인·계정 소속은 `LoginUser.teamId()`로 판단한다(`id()` 아님).
- 권한은 두 겹: `SecurityConfig`는 **기본 관리자 전용**이고 청소부에게는 GET, `PUT /api/rooms/*/status`, `PUT /api/me/password`만 연다(새 기능도 기본으로 막힘). 숙소·호실은 반드시 `PlaceAccess`로 꺼낸다(`findById` 직접 쓰지 않기). 남의 숙소는 404.
 관리자 계정은 화면에서 만들지 않는다(마스터가 SQL로, `docs/ADMIN.md`).

## 테스트 요령 (Windows 환경)
- 사용자가 8080 서버를 켜 두었을 수 있다. 확인용 서버는 `--args='--server.port=8081'`로 띄우고, 확인이 끝나면 끈다.
- Git Bash의 `curl`로 한글을 보내면 인코딩이 깨진다(400). 한글이 들어간 API 테스트는 Python(`urllib`, UTF-8)으로 한다.
- 브라우저 E2E: 테스트 HTML을 `build/resources/main/static/js/__e2e.html`에 잠깐 복사(소스 폴더에 넣지 않음. `js/` 아래여야 로그인 없이 열림) → `msedge --headless=new --disable-popup-blocking --dump-dom` → 결과를 `document.title`에 → 끝나면 삭제.
  - 보안 헤더(X-Frame-Options: DENY) 때문에 iframe 이 안 열린다. `window.open()` 으로 연 창을 조작한다.
  - ⚠️ 지도 화면(index.html)은 SSE 연결이 계속 열려 있어서 `--virtual-time-budget`이 끝나지 않는다(가상 시간은 네트워크 대기 중에 멈춤). 지도를 여는 테스트는 Python으로 Edge를 `--remote-debugging-port=9333`으로 띄우고 `http://127.0.0.1:9333/json`의 title을 읽은 뒤 Edge를 끈다. 다른 기기의 동작은 같은 Python에서 API로 흉내 낸다.
- 실시간 알림 확인: Python에서 계정마다 쿠키통을 따로 두고 스레드로 `/api/events`를 읽는다.
- 로그인이 필요한 API 테스트: 임시 관리자를 SQL(`crypt()`)로 넣고 Python `http.cookiejar`로 세션·XSRF-TOKEN 쿠키를 유지 → 끝나면 계정 삭제.
- Leaflet 팝업과 툴팁은 닫힐 때 약 0.2초 동안 페이드아웃된다. DOM을 셀 때는 마지막 팝업을 고르거나 잠깐 기다린다.
- 테스트 데이터는 반드시 정리한다. 사용자가 직접 만든 데이터(예: 운악채)는 건드리지 않는다.
