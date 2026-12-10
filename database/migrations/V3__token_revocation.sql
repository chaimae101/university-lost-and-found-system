-- Store revoked token identifiers (never the token itself) until each JWT expires.

CREATE TABLE revoked_tokens (
    jti CHAR(36) NOT NULL,
    user_id BIGINT UNSIGNED NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    revoked_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (jti),
    KEY ix_revoked_tokens_user (user_id, revoked_at),
    KEY ix_revoked_tokens_expiry (expires_at),
    CONSTRAINT fk_revoked_tokens_user
        FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT chk_revoked_token_expiry
        CHECK (expires_at > revoked_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;
