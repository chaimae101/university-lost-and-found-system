-- Invalidate existing JWTs immediately after suspension or role changes, and
-- track automatic report expiry warnings without changing existing report rows.

ALTER TABLE users
    ADD COLUMN auth_version INT UNSIGNED NOT NULL DEFAULT 0 AFTER account_status;

ALTER TABLE item_reports
    ADD COLUMN expiry_warning_sent_at DATETIME(6) NULL AFTER expires_at,
    ADD KEY ix_reports_expiry (publication_status, expires_at);
