-- 기존 회원은 가입일시로 채운다.
ALTER TABLE members
    ADD COLUMN created_at DATETIME(6) NULL,
    ADD COLUMN updated_at DATETIME(6) NULL;

UPDATE members SET created_at = registered_at, updated_at = registered_at;

ALTER TABLE members
    MODIFY COLUMN created_at DATETIME(6) NOT NULL,
    MODIFY COLUMN updated_at DATETIME(6) NOT NULL;
