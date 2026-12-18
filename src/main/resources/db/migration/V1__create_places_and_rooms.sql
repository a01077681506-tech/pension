-- V1: 숙소(places)와 호실(rooms) 테이블 만들기
--
-- ⚠️ Flyway 규칙: 한 번 DB 에 적용된 이 파일은 절대 수정하지 않는다.
--    테이블을 바꾸고 싶으면 V2__....sql 처럼 "새 파일"을 추가한다.

-- 숙소: 호실들을 묶는 단위 (예: 운악채)
CREATE TABLE places (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,   -- 1, 2, 3... DB 가 자동으로 번호를 매긴다
    name        VARCHAR(100) NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- 호실: 관리자가 지도 위에 그린 네모 하나 (예: 운악채 101호)
CREATE TABLE rooms (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    -- 어느 숙소의 호실인지. REFERENCES = 외래키: places 에 없는 번호는 넣을 수 없다
    place_id    BIGINT       NOT NULL REFERENCES places (id),

    name        VARCHAR(50)  NOT NULL,

    -- 네모의 위치: 남쪽·북쪽 위도, 서쪽·동쪽 경도 (숫자 4개면 네모 하나가 정해진다)
    south       DOUBLE PRECISION NOT NULL,
    west        DOUBLE PRECISION NOT NULL,
    north       DOUBLE PRECISION NOT NULL,
    east        DOUBLE PRECISION NOT NULL,

    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),

    -- 같은 숙소 안에 같은 이름의 호실이 두 개 생기지 않게
    CONSTRAINT uq_rooms_place_name UNIQUE (place_id, name),

    -- 말이 안 되는 네모(남쪽이 북쪽보다 위 등)는 DB 가 거절한다
    CONSTRAINT ck_rooms_bounds CHECK (south < north AND west < east)
);

-- "이 숙소의 호실 목록" 조회가 많으므로 place_id 로 빨리 찾을 수 있게 색인(index)을 만든다
CREATE INDEX ix_rooms_place_id ON rooms (place_id);
