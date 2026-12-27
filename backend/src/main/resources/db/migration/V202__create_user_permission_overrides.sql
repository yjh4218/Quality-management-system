CREATE TABLE IF NOT EXISTS user_permission_overrides (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    menu_key VARCHAR(80) NOT NULL,
    action VARCHAR(30) NOT NULL,
    effect VARCHAR(10) NOT NULL CHECK (effect IN ('ALLOW', 'DENY')),
    reason VARCHAR(500) NOT NULL,
    created_by VARCHAR(100) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_by VARCHAR(100),
    updated_at TIMESTAMP,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    -- 쓰는 행은 1, 삭제 표시한 행은 NULL. 쓰는 행끼리만 중복을 막는다(H2 는 조건부 유일 인덱스를 지원하지 않는다).
    active_marker INTEGER DEFAULT 1,
    CONSTRAINT ck_user_permission_overrides_active CHECK (
        (is_deleted = FALSE AND active_marker IS NOT NULL AND active_marker = 1)
        OR (is_deleted = TRUE AND active_marker IS NULL)),
    CONSTRAINT uk_user_permission_overrides_active UNIQUE (user_id, menu_key, action, active_marker)
);
