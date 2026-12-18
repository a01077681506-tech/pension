-- V3: 로그인 (관리자 / 청소부 / 알바)
--   users               : 계정 (관리자는 마스터가 DB 에 직접 넣고, 청소부·알바는 관리자가 화면에서 만든다)
--   places.owner_id     : 이 숙소를 운영하는 관리자 (관리자는 자기 숙소만 본다)
--   place_workers       : 청소부·알바를 어느 숙소에 배정했는지
--   room_status_history : 누가 바꿨는지(changed_by) 추가

-- ---------- 기존 데이터 정리 ----------
-- 사용자 결정: 지금까지 만든 숙소·호실은 지우고 로그인한 뒤 새로 그린다.
-- (지우지 않으면 "주인 없는 숙소"가 생겨 owner_id 를 필수로 만들 수 없다)
-- 백업: backup/before-step7.sql
DELETE FROM room_status_history;
DELETE FROM rooms;
DELETE FROM places;

-- ---------- 마스터가 SQL 로 관리자를 만들 때 쓰는 비밀번호 암호화 함수 ----------
-- crypt('비밀번호', gen_salt('bf')) → 앱(Spring)이 읽을 수 있는 BCrypt 해시가 만들어진다 (docs/ADMIN.md 참고)
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- ---------- 계정 ----------
-- 개인정보는 최소한으로: 로그인 아이디, 비밀번호 해시, 표시 이름만 저장한다
CREATE TABLE users (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username       VARCHAR(50)  NOT NULL UNIQUE,      -- 로그인 아이디
    password_hash  VARCHAR(100) NOT NULL,             -- 비밀번호 "원문"은 절대 저장하지 않는다. BCrypt 해시만
    display_name   VARCHAR(50)  NOT NULL,             -- 화면에 보일 이름 (예: 김청소)
    role           VARCHAR(20)  NOT NULL CHECK (role IN ('ADMIN', 'CLEANER', 'PART_TIMER')),
    -- 청소부·알바를 만든 관리자. 관리자 본인은 비워 둔다
    admin_id       BIGINT       REFERENCES users (id),
    -- 잠긴 계정은 로그인할 수 없다 (알바: 초기화하면 잠기고 관리자가 풀어 준다)
    locked         BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),

    -- 관리자는 admin_id 가 없고, 청소부·알바는 반드시 있다
    CONSTRAINT ck_users_admin CHECK ((role = 'ADMIN') = (admin_id IS NULL))
);

CREATE INDEX ix_users_admin ON users (admin_id);

-- ---------- 숙소의 주인 ----------
ALTER TABLE places ADD COLUMN owner_id BIGINT NOT NULL REFERENCES users (id);
CREATE INDEX ix_places_owner ON places (owner_id);

-- ---------- 숙소 배정 (청소부·알바 ↔ 숙소, 여러 대 여러) ----------
CREATE TABLE place_workers (
    place_id  BIGINT NOT NULL REFERENCES places (id) ON DELETE CASCADE,   -- 숙소를 지우면 배정도 사라진다
    user_id   BIGINT NOT NULL REFERENCES users (id)  ON DELETE CASCADE,   -- 계정을 지우면 배정도 사라진다
    PRIMARY KEY (place_id, user_id)                                       -- 같은 배정이 두 번 들어가지 않게
);

CREATE INDEX ix_place_workers_user ON place_workers (user_id);

-- ---------- 누가 상태를 바꿨나 ----------
-- 자동 복귀(AUTO_EXPIRE)는 사람이 없으므로 비어 있을 수 있다.
-- 계정을 지워도 이력은 읽을 수 있게, 그때의 이름을 함께 적어 둔다
ALTER TABLE room_status_history ADD COLUMN changed_by BIGINT REFERENCES users (id) ON DELETE SET NULL;
ALTER TABLE room_status_history ADD COLUMN changed_by_name VARCHAR(50);
