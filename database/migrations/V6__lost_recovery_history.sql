CREATE TABLE lost_recovery_history (
    history_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    lost_report_id BIGINT UNSIGNED NOT NULL,
    from_status VARCHAR(16) NULL,
    to_status VARCHAR(16) NOT NULL,
    changed_by BIGINT UNSIGNED NULL,
    reason VARCHAR(500) NULL,
    changed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (history_id),
    KEY ix_lost_recovery_timeline (lost_report_id, changed_at, history_id),
    KEY ix_lost_recovery_actor (changed_by, changed_at),
    CONSTRAINT fk_lost_recovery_report
        FOREIGN KEY (lost_report_id) REFERENCES lost_report_details (report_id) ON DELETE RESTRICT,
    CONSTRAINT fk_lost_recovery_actor
        FOREIGN KEY (changed_by) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT chk_lost_recovery_history_status
        CHECK (to_status IN ('OPEN', 'RECOVERED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;
