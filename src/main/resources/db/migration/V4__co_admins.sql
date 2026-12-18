-- V4: 관리자가 관리자를 만든다 (공동 관리자)
--
-- users.admin_id 의 뜻을 넓힌다:  "이 청소부·알바를 만든 관리자"  →  "소속 팀의 대표 관리자"
--   대표 관리자 (마스터가 DB 로 만든 관리자) : admin_id = 비어 있음. 팀 번호 = 자기 id
--   공동 관리자 (관리자가 앱에서 만든 관리자) : admin_id = 대표 id
--   청소부·알바                             : admin_id = 대표 id
-- 숙소 주인(places.owner_id)은 항상 대표 → 같은 팀 관리자는 같은 숙소를 함께 본다.
-- 지금까지의 데이터는 관리자가 모두 대표이고 청소부·알바의 admin_id 도 대표를 가리키므로 바꿀 것이 없다.

-- 이전 규칙: 관리자는 admin_id 가 반드시 비어 있어야 함 → 공동 관리자를 넣을 수 없다
ALTER TABLE users DROP CONSTRAINT ck_users_admin;
-- 새 규칙: 청소부·알바는 반드시 팀(대표)이 있어야 함. 관리자는 대표(비어 있음)일 수도, 공동(있음)일 수도
ALTER TABLE users ADD CONSTRAINT ck_users_team CHECK (role = 'ADMIN' OR admin_id IS NOT NULL);
