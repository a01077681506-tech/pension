-- V2: 청소 상태
--   status_types        : 상태 종류 (관리자가 이름·색을 바꿀 수 있음)
--   rooms               : 호실마다 "지금 상태" 칸 추가
--   room_status_history : 상태가 바뀔 때마다 한 줄씩 기록 (누가·언제·무엇에서 무엇으로)

-- ---------- 상태 종류 ----------
CREATE TABLE status_types (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name        VARCHAR(30) NOT NULL UNIQUE,
    color       CHAR(7)     NOT NULL CHECK (color ~ '^#[0-9a-fA-F]{6}$'),   -- 예: #ef4444
    -- 프로그램이 이해하는 "종류". 이름은 자유지만 동작은 이 값으로 정해진다
    category    VARCHAR(20) NOT NULL CHECK (category IN ('TODO', 'IN_PROGRESS', 'DONE', 'SKIP')),
    sort_order  INT         NOT NULL DEFAULT 0,          -- 화면에 보여줄 순서
    is_default  BOOLEAN     NOT NULL DEFAULT FALSE,      -- 새 호실·초기화·자동복귀 때 쓰는 상태 (딱 하나)
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),

    -- 기본 상태는 반드시 "해야 함(TODO)" 종류여야 한다
    CONSTRAINT ck_status_default_is_todo CHECK (NOT is_default OR category = 'TODO')
);

-- is_default = TRUE 인 줄이 두 개 이상 생기지 않게 (부분 UNIQUE 색인: TRUE 인 줄끼리만 중복 검사)
CREATE UNIQUE INDEX uq_status_types_single_default ON status_types (is_default) WHERE is_default;

INSERT INTO status_types (name, color, category, sort_order, is_default) VALUES
    ('청소 전',   '#ef4444', 'TODO',        10, TRUE),
    ('청소 중',   '#eab308', 'IN_PROGRESS', 20, FALSE),
    ('청소 완료', '#22c55e', 'DONE',        30, FALSE),
    ('연박',      '#3b82f6', 'SKIP',        40, FALSE),
    ('작업 제외', '#6b7280', 'SKIP',        50, FALSE);

-- ---------- 호실에 "지금 상태" 추가 ----------
-- 이미 저장된 호실이 있으므로: ① 빈 칸으로 추가 → ② 기본 상태로 채움 → ③ 필수(NOT NULL)로 변경
ALTER TABLE rooms ADD COLUMN status_type_id BIGINT REFERENCES status_types (id);
UPDATE rooms SET status_type_id = (SELECT id FROM status_types WHERE is_default);
ALTER TABLE rooms ALTER COLUMN status_type_id SET NOT NULL;

-- SKIP 상태의 종료일 (이 날짜가 되면 기본 상태로 자동 복귀). 없으면 무기한
ALTER TABLE rooms ADD COLUMN status_until DATE;
ALTER TABLE rooms ADD COLUMN status_changed_at TIMESTAMPTZ NOT NULL DEFAULT now();

-- 종료일이 지난 호실을 매일 찾아야 하므로 색인 (종료일이 있는 줄만)
CREATE INDEX ix_rooms_status_until ON rooms (status_until) WHERE status_until IS NOT NULL;

-- ---------- 상태 변경 이력 ----------
CREATE TABLE room_status_history (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- 호실을 지우면 그 호실의 이력도 함께 지운다 (이력만 남아 있어도 볼 곳이 없으므로)
    room_id         BIGINT      NOT NULL REFERENCES rooms (id) ON DELETE CASCADE,
    from_status_id  BIGINT      REFERENCES status_types (id),            -- 처음 기록이면 없을 수 있음
    to_status_id    BIGINT      NOT NULL REFERENCES status_types (id),
    status_until    DATE,
    -- 왜 바뀌었나: 사람이 직접(MANUAL) / 종료일이 지나 자동(AUTO_EXPIRE) / 관리자 일괄 초기화(RESET)
    reason          VARCHAR(20) NOT NULL CHECK (reason IN ('MANUAL', 'AUTO_EXPIRE', 'RESET')),
    changed_at      TIMESTAMPTZ NOT NULL DEFAULT now()
    -- changed_by (누가) 는 로그인 기능을 만드는 7단계에서 추가한다
);

CREATE INDEX ix_room_status_history_room ON room_status_history (room_id, changed_at DESC);
