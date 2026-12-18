-- V5: 로그인 시도 제한 + 초기화 때 로그아웃 (2026-12-18 코드 리뷰 A1, A4)
--
-- failed_logins       : 비밀번호를 연달아 틀린 횟수. 로그인에 성공하면 0으로 돌아간다
--                       5번이 되면 → 청소부·알바: 잠금(locked, 관리자가 풀어 줌)
--                                 → 관리자: 10분 동안 로그인 막기(login_blocked_until)
--                       (대표 관리자를 잠그면 앱에서 풀 사람이 없어서, 관리자는 잠시만 막는다)
-- login_blocked_until : 이 시각까지 로그인할 수 없다 (관리자만 쓴다). 비어 있으면 막힘 없음
-- sessions_revoked_at : 이 시각보다 "먼저" 로그인한 세션은 끊는다.
--                       숙소를 초기화하면 그 팀의 청소부·알바에게 지금 시각을 적는다 → 모두 로그아웃
--                       (세션은 서버 메모리에 있어서 DB 로 직접 지울 수 없다. 대신 요청마다 이 값과 비교한다)

ALTER TABLE users ADD COLUMN failed_logins       INT NOT NULL DEFAULT 0;
ALTER TABLE users ADD COLUMN login_blocked_until TIMESTAMPTZ;
ALTER TABLE users ADD COLUMN sessions_revoked_at TIMESTAMPTZ;
