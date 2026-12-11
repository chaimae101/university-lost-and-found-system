-- Version immutable matching snapshots by their public source data and keep review state.
ALTER TABLE match_suggestions
    ADD COLUMN source_fingerprint CHAR(64) NULL AFTER algorithm_version,
    ADD COLUMN current_snapshot BOOLEAN NOT NULL DEFAULT TRUE AFTER score_snapshot,
    ADD COLUMN review_status VARCHAR(16) NOT NULL DEFAULT 'PENDING' AFTER current_snapshot,
    ADD COLUMN reviewed_by BIGINT UNSIGNED NULL AFTER review_status,
    ADD COLUMN reviewed_at DATETIME(6) NULL AFTER reviewed_by;

UPDATE match_suggestions
SET source_fingerprint = SHA2(
        CONCAT(
            'legacy:', lost_report_id, ':', found_report_id, ':', algorithm_version, ':',
            DATE_FORMAT(created_at, '%Y%m%d%H%i%s.%f')
        ),
        256
    )
WHERE source_fingerprint IS NULL;

ALTER TABLE match_suggestions
    MODIFY COLUMN source_fingerprint CHAR(64) NOT NULL,
    DROP INDEX uq_match_pair_version,
    ADD UNIQUE KEY uq_match_pair_version_fingerprint
        (lost_report_id, found_report_id, algorithm_version, source_fingerprint),
    ADD KEY ix_match_current_review_rank (current_snapshot, review_status, score_snapshot, created_at),
    ADD KEY ix_match_reviewed_by (reviewed_by),
    ADD CONSTRAINT fk_match_suggestion_reviewer
        FOREIGN KEY (reviewed_by) REFERENCES users (user_id) ON DELETE RESTRICT,
    ADD CONSTRAINT chk_match_review_status
        CHECK (review_status IN ('PENDING', 'CONFIRMED', 'DISMISSED')),
    ADD CONSTRAINT chk_match_review_metadata
        CHECK (
            (review_status = 'PENDING' AND reviewed_by IS NULL AND reviewed_at IS NULL)
            OR (review_status IN ('CONFIRMED', 'DISMISSED')
                AND reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL)
        );

CREATE TABLE match_review_history (
    history_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    suggestion_id BIGINT UNSIGNED NOT NULL,
    from_status VARCHAR(16) NULL,
    to_status VARCHAR(16) NOT NULL,
    changed_by BIGINT UNSIGNED NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    changed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (history_id),
    KEY ix_match_review_timeline (suggestion_id, changed_at, history_id),
    KEY ix_match_review_actor (changed_by, changed_at),
    CONSTRAINT fk_match_review_history_suggestion
        FOREIGN KEY (suggestion_id) REFERENCES match_suggestions (suggestion_id) ON DELETE RESTRICT,
    CONSTRAINT fk_match_review_history_actor
        FOREIGN KEY (changed_by) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT chk_match_review_history_from
        CHECK (from_status IS NULL OR from_status IN ('PENDING', 'CONFIRMED', 'DISMISSED')),
    CONSTRAINT chk_match_review_history_to
        CHECK (to_status IN ('CONFIRMED', 'DISMISSED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

-- Defaults are deliberately separate from scoring weights and are admin-configurable.
INSERT INTO system_settings (setting_key, setting_value)
SELECT 'matching.minimum_score', '45'
WHERE NOT EXISTS (
    SELECT 1 FROM system_settings WHERE setting_key = 'matching.minimum_score'
);

INSERT INTO system_settings (setting_key, setting_value)
SELECT 'matching.strong_score', '75'
WHERE NOT EXISTS (
    SELECT 1 FROM system_settings WHERE setting_key = 'matching.strong_score'
);

-- Only one non-cancelled handover may exist for an item; completion keeps the key and cancellation frees it.
ALTER TABLE handover_records
    ADD COLUMN active_or_completed_report_id BIGINT UNSIGNED
        GENERATED ALWAYS AS (
            CASE WHEN outcome <> 'CANCELLED' THEN found_report_id ELSE NULL END
        ) STORED
        AFTER completed_report_id,
    ADD UNIQUE KEY uq_handover_one_non_cancelled_per_item (active_or_completed_report_id);

CREATE TABLE handover_status_history (
    history_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    handover_id BIGINT UNSIGNED NOT NULL,
    from_outcome VARCHAR(16) NULL,
    to_outcome VARCHAR(16) NOT NULL,
    changed_by BIGINT UNSIGNED NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    changed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (history_id),
    KEY ix_handover_history_timeline (handover_id, changed_at, history_id),
    KEY ix_handover_history_actor (changed_by, changed_at),
    CONSTRAINT fk_handover_history_record
        FOREIGN KEY (handover_id) REFERENCES handover_records (handover_id) ON DELETE RESTRICT,
    CONSTRAINT fk_handover_history_actor
        FOREIGN KEY (changed_by) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT chk_handover_history_from
        CHECK (from_outcome IS NULL OR from_outcome IN ('SCHEDULED', 'CANCELLED', 'COMPLETED')),
    CONSTRAINT chk_handover_history_to
        CHECK (to_outcome IN ('SCHEDULED', 'CANCELLED', 'COMPLETED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

-- Preserve a baseline history entry for handovers created before this migration.
INSERT INTO handover_status_history
    (handover_id, from_outcome, to_outcome, changed_by, reason, changed_at)
SELECT handover_id, NULL, outcome, recorded_by,
       'Initial status captured by V8 migration', created_at
FROM handover_records;
