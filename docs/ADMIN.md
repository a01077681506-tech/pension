# 관리자 계정 관리 (마스터 전용)

**대표 관리자**는 마스터가 DB에 직접 넣는다. 대표 관리자 한 명 = 팀 하나 (숙소·계정을 따로 운영).
공동 관리자·청소부·알바는 관리자가 화면의 **"계정"** 버튼에서 만든다. 공동 관리자는 대표와 같은 숙소를 함께 관리한다.
대표 관리자 계정은 앱에서 아무도 바꾸거나 지울 수 없다. 대표의 비밀번호·잠금은 아래 SQL로 한다.

## 1. DB에 접속하기

**방법 A: IntelliJ의 Database 창 (추천)**
Database 창 → `+` → Data Source → PostgreSQL → `.env`의 `DB_NAME`, `DB_USER`, `DB_PASSWORD` 입력 (Host `localhost`, Port `5432`).
그다음 Query Console을 열고 아래 SQL을 실행한다. 한글이 깨지지 않는다.

**방법 B: 터미널**
```
docker exec -it mapdashboard-db psql -U <DB_USER> -d <DB_NAME>
```
Windows 터미널에서는 한글 이름이 깨질 수 있다. 한글을 넣을 때는 방법 A를 쓴다.

## 2. 대표 관리자 만들기 (새 팀)

```sql
INSERT INTO users (username, password_hash, display_name, role)
VALUES ('아이디', crypt('비밀번호', gen_salt('bf')), '표시 이름', 'ADMIN');
```

- `admin_id`를 비워 두면 대표 관리자가 된다.
- `crypt(..., gen_salt('bf'))`: DB가 비밀번호를 BCrypt로 암호화해서 저장한다. **원문은 어디에도 남지 않는다.**
- 아이디는 영문·숫자를 추천한다. 휴대폰 자판에서 입력하기 쉽다.
- 비밀번호는 4자 이상 (앱과 같은 규칙).

## 3. 자주 쓰는 SQL

```sql
-- 계정 목록 (비밀번호 해시는 빼고)
SELECT id, username, display_name, role, admin_id, locked FROM users ORDER BY id;

-- 비밀번호 바꾸기 (잊어버렸을 때)
UPDATE users SET password_hash = crypt('새비밀번호', gen_salt('bf')), updated_at = now()
WHERE username = '아이디';

-- 잠금 / 잠금 해제
UPDATE users SET locked = TRUE  WHERE username = '아이디';
UPDATE users SET locked = FALSE, failed_logins = 0 WHERE username = '아이디';

-- 관리자가 비밀번호를 5번 틀려 10분 동안 막혔을 때, 기다리지 않고 바로 풀기
UPDATE users SET login_blocked_until = NULL, failed_logins = 0 WHERE username = '아이디';
```

비밀번호를 연달아 5번 틀리면: 청소부·알바는 잠기고(관리자가 계정 관리에서 풀어 줌), 관리자는 10분 동안 로그인이 막힌다.

대표 관리자 계정은 지우지 않는다. 숙소의 주인(`places.owner_id`)이고 팀원들이 대표를 가리키고 있어서 DB가 삭제를 거절한다.
더 이상 쓰지 않는 대표 관리자는 잠근다.
