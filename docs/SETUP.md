# 다른 PC에서 서버 켜기

새 PC(Windows)에서 이 저장소를 받아 http://localhost:8080 까지 띄우는 순서.
**비밀값(.env, V-World 키)과 DB 데이터는 GitHub에 없다.** 옛 PC에서 따로 옮기거나 새로 만든다.

## 0. 옮겨 둘 것 (옛 PC에서, USB·메신저 등으로)

| 무엇 | 옛 PC 위치 | 없으면 |
|---|---|---|
| `.env` | 프로젝트 폴더 바로 아래 | 아래 2-1처럼 새로 만든다 (DB 비밀번호는 아무거나 새로 정해도 됨, 새 DB 라면) |
| `application-local.properties` | 프로젝트 폴더 바로 아래 | V-World 키를 다시 확인해서 새로 만든다 (2-2) |
| DB 데이터 (숙소·호실·계정) | Docker 안 | 새 DB 로 시작하고 대표 관리자를 다시 만든다 (5-B) |

DB 데이터를 옮기려면 옛 PC에서 백업 파일을 만든다 (DB 가 켜져 있어야 함):
```
docker exec mapdashboard-db pg_dump -U <DB_USER> -d <DB_NAME> > backup/move.sql
```
`<DB_USER>`, `<DB_NAME>` 은 `.env` 에 적힌 값. 2026-12-18 에 만든 백업이 `backup/before-move-20261218.sql` 에 있다. 그 뒤에 숙소·계정을 바꿨다면 새로 만든다.

## 1. 설치할 프로그램

| 프로그램 | 왜 | 설치 |
|---|---|---|
| Git | 코드 받기·올리기 | `winget install Git.Git` |
| IntelliJ IDEA | 코드 편집. JDK 21 도 여기서 받을 수 있다 | JetBrains Toolbox 또는 공식 사이트 |
| JDK 21 | 서버(Spring Boot) 실행 | IntelliJ: File → Project Structure → SDK → Download JDK → 21. 또는 `winget install EclipseAdoptium.Temurin.21.JDK` |
| Rancher Desktop | DB(PostgreSQL)를 Docker 로 띄우기 | `winget install SUSE.RancherDesktop`. 설정에서 **Container Engine = dockerd (moby)** |
| Node.js LTS | React 화면 만들기·빌드 (`frontend/`). 서버만 켤 거면 없어도 됨 | `winget install OpenJS.NodeJS.LTS` |

설치한 뒤에는 터미널·IntelliJ 를 새로 연다 (새 프로그램 경로가 그때부터 잡힌다).

## 2. 코드 받기와 비밀값 파일

```
git clone https://github.com/a01077681506-tech/pension.git
cd pension
```
(GitHub 로그인 창이 뜨면 로그인. 그 뒤로는 Windows 자격 증명 관리자가 기억한다)

### 2-1. `.env` (프로젝트 폴더 바로 아래)
옛 PC 파일을 그대로 복사한다. 없으면 이렇게 새로 만든다:
```
DB_NAME=mapdashboard
DB_USER=mapdashboard
DB_PASSWORD=원하는비밀번호
```
Docker(DB 만들 때)와 Spring(DB 접속할 때)이 이 파일을 함께 읽는다.

### 2-2. `application-local.properties` (프로젝트 폴더 바로 아래)
```
vworld.api-key=V-World에서받은키
```
- 키는 V-World(https://www.vworld.kr) → 마이페이지 → 인증키 관리에서 확인한다.
- 키를 받을 때 등록한 서비스 URL 이 `http://localhost:8080` 이라서 새 PC 에서도 그대로 쓸 수 있다.
- 키가 없어도 서버는 켜진다. 지도 배경과 주소 검색만 안 된다.

## 3. DB 켜기

Rancher Desktop 을 실행하고, 다 켜질 때까지(처음에는 몇 분) 기다린 뒤:
```
docker compose up -d
docker compose ps          # mapdashboard-db 가 running (healthy) 이면 성공
```
처음 한 번은 PostgreSQL 이미지를 내려받는다.

## 4. 옛 데이터 넣기 (옮겨 온 경우만)

**서버를 처음 켜기 전에** 넣는다. 백업 파일에 표 만드는 내용까지 들어 있어서, 빈 DB 에 넣어야 한다.
```
docker exec -i mapdashboard-db psql -U <DB_USER> -d <DB_NAME> < backup/move.sql
```
이미 서버를 켜서 빈 표가 생겼다면, DB 를 지우고 3번부터 다시 한다 (**데이터가 전부 지워진다**, 새 PC 에서만):
```
docker compose down -v
```

## 5. 서버 켜기

```
./gradlew bootRun
```
(IntelliJ 에서는 `MapdashboardApplication` 실행 버튼으로 켜도 된다)
- 처음에는 Gradle 이 필요한 부품을 내려받느라 몇 분 걸린다.
- 서버가 켜질 때 Flyway 가 표를 만들거나(새 DB) 빠진 변경만 더한다(옮겨 온 DB).
- http://localhost:8080 을 연다.

### 5-A. 옛 데이터를 넣었다면
옛 PC 와 같은 아이디·비밀번호로 로그인한다.

### 5-B. 새 DB 라면
계정이 하나도 없어서 로그인할 수 없다. 대표 관리자를 SQL 로 만든다 → `docs/ADMIN.md` 의 "2. 대표 관리자 만들기".

## 6. 확인

```
./gradlew test             # DB 가 켜져 있어야 통과. 자동 테스트가 전부 통과하면 정상
```

React 화면(만드는 중)도 보려면:
```
cd frontend
npm install                # 처음 한 번 (node_modules 를 내려받는다)
npm run build              # → http://localhost:8080/react/  (서버를 다시 켜거나 새로고침)
npm run dev                # 개발용: http://localhost:5173/react/ (8080 서버도 켜 둔 채로)
```

## 자주 막히는 곳

| 증상 | 원인 · 해결 |
|---|---|
| `docker` 명령이 `could not dial Hyper-V socket` 오류 | Docker 엔진이 아직 안 켜졌거나 고장. Rancher Desktop 이 다 켜질 때까지 기다린다. 계속되면 Rancher Desktop → Troubleshooting → Reset Kubernetes / Factory Reset (DB 데이터도 지워지니 백업부터) |
| 서버가 `Connection refused` (5432) 로 안 켜짐 | DB 가 꺼져 있다 → 3번 |
| 서버가 `password authentication failed` | `.env` 의 비밀번호가 DB 를 처음 만들 때와 다르다. 새 PC 면 `docker compose down -v` 후 다시 |
| 8080 이 이미 사용 중 | 다른 서버가 켜져 있다. 끄거나 `./gradlew bootRun --args='--server.port=8081'` |
| `node` / `npm` 을 못 찾음 | 설치 후 터미널을 새로 연다 |
| 지도가 회색, 주소 검색 실패 | `application-local.properties` 의 V-World 키 확인 |
