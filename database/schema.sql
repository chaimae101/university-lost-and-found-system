-- Generated schema snapshot from all DDL migrations; edit migrations, then regenerate.

-- University Lost and Found Management System
-- MySQL 8.4 / InnoDB. All application timestamps are stored as UTC.
-- Never add passwords, private evidence, or environment-specific secrets here.

CREATE TABLE roles (
    role_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    role_code VARCHAR(32) NOT NULL,
    display_name VARCHAR(80) NOT NULL,
    PRIMARY KEY (role_id),
    UNIQUE KEY uq_roles_code (role_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE users (
    user_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    email VARCHAR(254) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    affiliation_status VARCHAR(24) NOT NULL DEFAULT 'UNVERIFIED',
    account_status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (user_id),
    UNIQUE KEY uq_users_email (email),
    KEY ix_users_status_created (account_status, created_at),
    CONSTRAINT chk_users_affiliation
        CHECK (affiliation_status IN ('UNVERIFIED', 'PENDING', 'VERIFIED', 'REJECTED')),
    CONSTRAINT chk_users_account_status
        CHECK (account_status IN ('ACTIVE', 'SUSPENDED', 'CLOSED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE user_roles (
    user_id BIGINT UNSIGNED NOT NULL,
    role_id BIGINT UNSIGNED NOT NULL,
    assigned_by BIGINT UNSIGNED NULL,
    assigned_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (user_id, role_id),
    KEY ix_user_roles_role (role_id),
    KEY ix_user_roles_assigned_by (assigned_by),
    CONSTRAINT fk_user_roles_user
        FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT fk_user_roles_role
        FOREIGN KEY (role_id) REFERENCES roles (role_id) ON DELETE RESTRICT,
    CONSTRAINT fk_user_roles_assigner
        FOREIGN KEY (assigned_by) REFERENCES users (user_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE categories (
    category_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    category_code VARCHAR(48) NOT NULL,
    display_name VARCHAR(100) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (category_id),
    UNIQUE KEY uq_categories_code (category_code),
    UNIQUE KEY uq_categories_display_name (display_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE campus_locations (
    location_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    location_code VARCHAR(64) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    building_name VARCHAR(120) NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (location_id),
    UNIQUE KEY uq_campus_locations_code (location_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE storage_arrangements (
    arrangement_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    arrangement_code VARCHAR(48) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    instructions TEXT NULL,
    requires_custodian BOOLEAN NOT NULL DEFAULT FALSE,
    requires_storage_location BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (arrangement_id),
    UNIQUE KEY uq_storage_arrangements_code (arrangement_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE storage_locations (
    storage_location_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    location_code VARCHAR(64) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    campus_location_id BIGINT UNSIGNED NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (storage_location_id),
    UNIQUE KEY uq_storage_locations_code (location_code),
    KEY ix_storage_locations_campus (campus_location_id),
    CONSTRAINT fk_storage_locations_campus
        FOREIGN KEY (campus_location_id) REFERENCES campus_locations (location_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE item_reports (
    report_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    report_kind VARCHAR(8) NOT NULL,
    reporter_id BIGINT UNSIGNED NOT NULL,
    category_id BIGINT UNSIGNED NOT NULL,
    event_location_id BIGINT UNSIGNED NULL,
    title VARCHAR(160) NOT NULL,
    public_description TEXT NOT NULL,
    occurred_at DATETIME(6) NULL,
    publication_status VARCHAR(24) NOT NULL DEFAULT 'SUBMITTED',
    expires_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (report_id),
    UNIQUE KEY uq_item_reports_id_kind (report_id, report_kind),
    KEY ix_reports_public_search (report_kind, publication_status, created_at, report_id),
    KEY ix_reports_category_status (category_id, publication_status, report_kind),
    KEY ix_reports_event_location (event_location_id, occurred_at),
    KEY ix_reports_reporter_status (reporter_id, publication_status, created_at),
    FULLTEXT KEY ft_reports_public_text (title, public_description),
    CONSTRAINT fk_reports_reporter
        FOREIGN KEY (reporter_id) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT fk_reports_category
        FOREIGN KEY (category_id) REFERENCES categories (category_id) ON DELETE RESTRICT,
    CONSTRAINT fk_reports_event_location
        FOREIGN KEY (event_location_id) REFERENCES campus_locations (location_id) ON DELETE RESTRICT,
    CONSTRAINT chk_reports_kind
        CHECK (report_kind IN ('LOST', 'FOUND')),
    CONSTRAINT chk_reports_publication_status
        CHECK (publication_status IN (
            'SUBMITTED', 'IN_REVIEW', 'PUBLISHED', 'REJECTED',
            'WITHDRAWN', 'EXPIRED', 'ARCHIVED'
        )),
    CONSTRAINT chk_reports_expiry
        CHECK (expires_at IS NULL OR expires_at > created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE lost_report_details (
    report_id BIGINT UNSIGNED NOT NULL,
    recovery_status VARCHAR(16) NOT NULL DEFAULT 'OPEN',
    private_identifiers TEXT NULL,
    PRIMARY KEY (report_id),
    CONSTRAINT fk_lost_details_report
        FOREIGN KEY (report_id) REFERENCES item_reports (report_id) ON DELETE RESTRICT,
    CONSTRAINT chk_lost_recovery_status
        CHECK (recovery_status IN ('OPEN', 'RECOVERED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE found_report_details (
    report_id BIGINT UNSIGNED NOT NULL,
    found_item_status VARCHAR(32) NOT NULL DEFAULT 'AWAITING_STORAGE',
    PRIMARY KEY (report_id),
    CONSTRAINT fk_found_details_report
        FOREIGN KEY (report_id) REFERENCES item_reports (report_id) ON DELETE RESTRICT,
    CONSTRAINT chk_found_item_status
        CHECK (found_item_status IN (
            'AWAITING_STORAGE', 'AVAILABLE', 'RESERVED_FOR_COLLECTION', 'RETURNED'
        ))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE report_status_history (
    history_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    report_id BIGINT UNSIGNED NOT NULL,
    from_status VARCHAR(24) NULL,
    to_status VARCHAR(24) NOT NULL,
    changed_by BIGINT UNSIGNED NULL,
    reason VARCHAR(500) NULL,
    changed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (history_id),
    KEY ix_report_history_timeline (report_id, changed_at, history_id),
    KEY ix_report_history_actor (changed_by, changed_at),
    CONSTRAINT fk_report_history_report
        FOREIGN KEY (report_id) REFERENCES item_reports (report_id) ON DELETE RESTRICT,
    CONSTRAINT fk_report_history_actor
        FOREIGN KEY (changed_by) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT chk_report_history_status
        CHECK (to_status IN (
            'SUBMITTED', 'IN_REVIEW', 'PUBLISHED', 'REJECTED',
            'WITHDRAWN', 'EXPIRED', 'ARCHIVED'
        ))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE item_state_history (
    history_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    found_report_id BIGINT UNSIGNED NOT NULL,
    from_state VARCHAR(32) NULL,
    to_state VARCHAR(32) NOT NULL,
    changed_by BIGINT UNSIGNED NULL,
    reason VARCHAR(500) NULL,
    changed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (history_id),
    KEY ix_item_state_timeline (found_report_id, changed_at, history_id),
    CONSTRAINT fk_item_state_found_report
        FOREIGN KEY (found_report_id) REFERENCES found_report_details (report_id) ON DELETE RESTRICT,
    CONSTRAINT fk_item_state_actor
        FOREIGN KEY (changed_by) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT chk_item_state
        CHECK (to_state IN (
            'AWAITING_STORAGE', 'AVAILABLE', 'RESERVED_FOR_COLLECTION', 'RETURNED'
        ))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE custody_events (
    custody_event_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    found_report_id BIGINT UNSIGNED NOT NULL,
    arrangement_id BIGINT UNSIGNED NOT NULL,
    storage_location_id BIGINT UNSIGNED NULL,
    custodian_user_id BIGINT UNSIGNED NULL,
    recorded_by BIGINT UNSIGNED NOT NULL,
    event_type VARCHAR(24) NOT NULL,
    notes VARCHAR(1000) NULL,
    occurred_at DATETIME(6) NOT NULL,
    recorded_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (custody_event_id),
    KEY ix_custody_current_lookup (found_report_id, occurred_at, custody_event_id),
    KEY ix_custody_arrangement (arrangement_id, occurred_at),
    KEY ix_custody_location (storage_location_id, occurred_at),
    KEY ix_custody_custodian (custodian_user_id, occurred_at),
    CONSTRAINT fk_custody_found_report
        FOREIGN KEY (found_report_id) REFERENCES found_report_details (report_id) ON DELETE RESTRICT,
    CONSTRAINT fk_custody_arrangement
        FOREIGN KEY (arrangement_id) REFERENCES storage_arrangements (arrangement_id) ON DELETE RESTRICT,
    CONSTRAINT fk_custody_storage_location
        FOREIGN KEY (storage_location_id) REFERENCES storage_locations (storage_location_id) ON DELETE RESTRICT,
    CONSTRAINT fk_custody_custodian
        FOREIGN KEY (custodian_user_id) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT fk_custody_recorder
        FOREIGN KEY (recorded_by) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT chk_custody_event_type
        CHECK (event_type IN ('REPORTED', 'DEPOSITED', 'TRANSFERRED', 'RELEASED', 'COLLECTED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE match_factor_types (
    factor_code VARCHAR(32) NOT NULL,
    display_name VARCHAR(80) NOT NULL,
    PRIMARY KEY (factor_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE match_suggestions (
    suggestion_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    lost_report_id BIGINT UNSIGNED NOT NULL,
    found_report_id BIGINT UNSIGNED NOT NULL,
    algorithm_version VARCHAR(40) NOT NULL,
    score_snapshot DECIMAL(5,2) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (suggestion_id),
    UNIQUE KEY uq_match_pair_version (lost_report_id, found_report_id, algorithm_version),
    UNIQUE KEY uq_match_suggestion_report_pair (suggestion_id, lost_report_id, found_report_id),
    KEY ix_match_lost_rank (lost_report_id, score_snapshot, created_at),
    KEY ix_match_found_rank (found_report_id, score_snapshot, created_at),
    CONSTRAINT fk_match_lost_report
        FOREIGN KEY (lost_report_id) REFERENCES item_reports (report_id) ON DELETE RESTRICT,
    CONSTRAINT fk_match_found_report
        FOREIGN KEY (found_report_id) REFERENCES item_reports (report_id) ON DELETE RESTRICT,
    CONSTRAINT chk_match_not_same_report
        CHECK (lost_report_id <> found_report_id),
    CONSTRAINT chk_match_score_range
        CHECK (score_snapshot >= 0 AND score_snapshot <= 100)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE match_factors (
    suggestion_id BIGINT UNSIGNED NOT NULL,
    factor_code VARCHAR(32) NOT NULL,
    contribution_points DECIMAL(6,2) NOT NULL,
    explanation_code VARCHAR(64) NOT NULL,
    PRIMARY KEY (suggestion_id, factor_code),
    KEY ix_match_factors_code (factor_code),
    CONSTRAINT fk_match_factor_suggestion
        FOREIGN KEY (suggestion_id) REFERENCES match_suggestions (suggestion_id) ON DELETE RESTRICT,
    CONSTRAINT fk_match_factor_type
        FOREIGN KEY (factor_code) REFERENCES match_factor_types (factor_code) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE match_dismissals (
    suggestion_id BIGINT UNSIGNED NOT NULL,
    user_id BIGINT UNSIGNED NOT NULL,
    dismissed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (suggestion_id, user_id),
    KEY ix_match_dismissals_user (user_id, dismissed_at),
    CONSTRAINT fk_match_dismissal_suggestion
        FOREIGN KEY (suggestion_id) REFERENCES match_suggestions (suggestion_id) ON DELETE RESTRICT,
    CONSTRAINT fk_match_dismissal_user
        FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE claims (
    claim_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    found_report_id BIGINT UNSIGNED NOT NULL,
    claimant_id BIGINT UNSIGNED NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    private_submission TEXT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (claim_id),
    UNIQUE KEY uq_claim_id_found_report (claim_id, found_report_id),
    KEY ix_claims_item_status (found_report_id, status, created_at),
    KEY ix_claims_claimant_status (claimant_id, status, created_at),
    CONSTRAINT fk_claims_found_report
        FOREIGN KEY (found_report_id) REFERENCES found_report_details (report_id) ON DELETE RESTRICT,
    CONSTRAINT fk_claims_claimant
        FOREIGN KEY (claimant_id) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT chk_claim_status
        CHECK (status IN (
            'PENDING', 'UNDER_REVIEW', 'ADDITIONAL_INFO_REQUESTED',
            'APPROVED', 'REJECTED', 'CANCELLED'
        ))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE claim_evidence (
    evidence_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    claim_id BIGINT UNSIGNED NOT NULL,
    uploaded_by BIGINT UNSIGNED NOT NULL,
    object_key VARCHAR(512) NOT NULL,
    media_type VARCHAR(100) NOT NULL,
    size_bytes BIGINT UNSIGNED NOT NULL,
    sha256_hex CHAR(64) NOT NULL,
    uploaded_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (evidence_id),
    UNIQUE KEY uq_claim_evidence_object_key (object_key),
    KEY ix_claim_evidence_claim (claim_id, uploaded_at),
    CONSTRAINT fk_claim_evidence_claim
        FOREIGN KEY (claim_id) REFERENCES claims (claim_id) ON DELETE RESTRICT,
    CONSTRAINT fk_claim_evidence_uploader
        FOREIGN KEY (uploaded_by) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT chk_claim_evidence_size
        CHECK (size_bytes > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE claim_status_history (
    history_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    claim_id BIGINT UNSIGNED NOT NULL,
    from_status VARCHAR(32) NULL,
    to_status VARCHAR(32) NOT NULL,
    changed_by BIGINT UNSIGNED NULL,
    decision_reason VARCHAR(1000) NULL,
    changed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (history_id),
    KEY ix_claim_history_timeline (claim_id, changed_at, history_id),
    KEY ix_claim_history_actor (changed_by, changed_at),
    CONSTRAINT fk_claim_history_claim
        FOREIGN KEY (claim_id) REFERENCES claims (claim_id) ON DELETE RESTRICT,
    CONSTRAINT fk_claim_history_actor
        FOREIGN KEY (changed_by) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT chk_claim_history_status
        CHECK (to_status IN (
            'PENDING', 'UNDER_REVIEW', 'ADDITIONAL_INFO_REQUESTED',
            'APPROVED', 'REJECTED', 'CANCELLED'
        ))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE item_images (
    image_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    report_id BIGINT UNSIGNED NOT NULL,
    uploaded_by BIGINT UNSIGNED NOT NULL,
    object_key VARCHAR(512) NOT NULL,
    media_type VARCHAR(100) NOT NULL,
    size_bytes BIGINT UNSIGNED NOT NULL,
    sha256_hex CHAR(64) NOT NULL,
    alt_text VARCHAR(250) NULL,
    uploaded_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (image_id),
    UNIQUE KEY uq_item_images_object_key (object_key),
    KEY ix_item_images_report (report_id, uploaded_at),
    CONSTRAINT fk_item_images_report
        FOREIGN KEY (report_id) REFERENCES item_reports (report_id) ON DELETE RESTRICT,
    CONSTRAINT fk_item_images_uploader
        FOREIGN KEY (uploaded_by) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT chk_item_image_size
        CHECK (size_bytes > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE handover_records (
    handover_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    found_report_id BIGINT UNSIGNED NOT NULL,
    claim_id BIGINT UNSIGNED NOT NULL,
    recorded_by BIGINT UNSIGNED NOT NULL,
    outcome VARCHAR(16) NOT NULL DEFAULT 'SCHEDULED',
    scheduled_at DATETIME(6) NULL,
    completed_at DATETIME(6) NULL,
    collection_instructions VARCHAR(1000) NULL,
    completion_notes VARCHAR(1000) NULL,
    completed_report_id BIGINT UNSIGNED
        GENERATED ALWAYS AS (
            CASE WHEN outcome = 'COMPLETED' THEN found_report_id ELSE NULL END
        ) STORED,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (handover_id),
    UNIQUE KEY uq_handover_one_completed_per_item (completed_report_id),
    KEY ix_handover_item_schedule (found_report_id, outcome, scheduled_at),
    KEY ix_handover_claim (claim_id),
    CONSTRAINT fk_handover_found_report
        FOREIGN KEY (found_report_id) REFERENCES found_report_details (report_id) ON DELETE RESTRICT,
    CONSTRAINT fk_handover_claim_item
        FOREIGN KEY (claim_id, found_report_id) REFERENCES claims (claim_id, found_report_id) ON DELETE RESTRICT,
    CONSTRAINT fk_handover_recorder
        FOREIGN KEY (recorded_by) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT chk_handover_outcome
        CHECK (outcome IN ('SCHEDULED', 'CANCELLED', 'COMPLETED')),
    CONSTRAINT chk_handover_completion_time
        CHECK (
            (outcome = 'COMPLETED' AND completed_at IS NOT NULL)
            OR (outcome <> 'COMPLETED' AND completed_at IS NULL)
        )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE notifications (
    notification_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    recipient_id BIGINT UNSIGNED NOT NULL,
    event_type VARCHAR(48) NOT NULL,
    title VARCHAR(160) NOT NULL,
    body VARCHAR(500) NOT NULL,
    report_id BIGINT UNSIGNED NULL,
    claim_id BIGINT UNSIGNED NULL,
    suggestion_id BIGINT UNSIGNED NULL,
    read_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (notification_id),
    KEY ix_notifications_inbox (recipient_id, read_at, created_at),
    CONSTRAINT fk_notifications_recipient
        FOREIGN KEY (recipient_id) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT fk_notifications_report
        FOREIGN KEY (report_id) REFERENCES item_reports (report_id) ON DELETE RESTRICT,
    CONSTRAINT fk_notifications_claim
        FOREIGN KEY (claim_id) REFERENCES claims (claim_id) ON DELETE RESTRICT,
    CONSTRAINT fk_notifications_suggestion
        FOREIGN KEY (suggestion_id) REFERENCES match_suggestions (suggestion_id) ON DELETE RESTRICT,
    CONSTRAINT chk_notification_single_resource
        CHECK (
            (report_id IS NOT NULL) + (claim_id IS NOT NULL) + (suggestion_id IS NOT NULL) = 1
        )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE audit_logs (
    audit_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    actor_id BIGINT UNSIGNED NULL,
    action_code VARCHAR(64) NOT NULL,
    resource_type VARCHAR(48) NOT NULL,
    resource_id BIGINT UNSIGNED NULL,
    event_summary VARCHAR(1000) NULL,
    occurred_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (audit_id),
    KEY ix_audit_timeline (occurred_at, audit_id),
    KEY ix_audit_actor (actor_id, occurred_at),
    KEY ix_audit_resource (resource_type, resource_id, occurred_at),
    CONSTRAINT fk_audit_actor
        FOREIGN KEY (actor_id) REFERENCES users (user_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE system_settings (
    setting_key VARCHAR(100) NOT NULL,
    setting_value VARCHAR(500) NOT NULL,
    updated_by BIGINT UNSIGNED NULL,
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (setting_key),
    CONSTRAINT fk_system_settings_updater
        FOREIGN KEY (updated_by) REFERENCES users (user_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

CREATE TABLE admin_bootstrap_state (
    singleton_id TINYINT UNSIGNED NOT NULL,
    completed_at DATETIME(6) NULL,
    completed_by BIGINT UNSIGNED NULL,
    PRIMARY KEY (singleton_id),
    CONSTRAINT chk_admin_bootstrap_singleton CHECK (singleton_id = 1),
    CONSTRAINT fk_admin_bootstrap_user
        FOREIGN KEY (completed_by) REFERENCES users (user_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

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

-- Keep identifying details private for both lost and found reports.
ALTER TABLE found_report_details
    ADD COLUMN private_identifiers TEXT NULL AFTER found_item_status;

-- A finder may be the temporary custodian for a finder-held arrangement.
-- Other arrangements require staff/location confirmation as configured.
ALTER TABLE storage_arrangements
    ADD COLUMN reporter_may_be_custodian BOOLEAN NOT NULL DEFAULT FALSE
        AFTER requires_custodian;

UPDATE storage_arrangements
SET reporter_may_be_custodian = TRUE
WHERE arrangement_code = 'FINDER_HELD';

-- Preserve the reporter's location wording even when the campus has not
-- configured a matching canonical location record yet.
ALTER TABLE item_reports
    ADD COLUMN event_location_description VARCHAR(200) NOT NULL DEFAULT 'Not specified'
        AFTER event_location_id,
    DROP INDEX ft_reports_public_text,
    ADD FULLTEXT KEY ft_reports_public_text (title, public_description, event_location_description);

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

-- Enforce one non-terminal claim per claimant/report, including concurrent submissions.
ALTER TABLE claims
    ADD COLUMN active_claimant_id BIGINT UNSIGNED
        GENERATED ALWAYS AS (
            CASE
                WHEN status IN (
                    'PENDING', 'UNDER_REVIEW', 'ADDITIONAL_INFO_REQUESTED', 'APPROVED'
                ) THEN claimant_id
                ELSE NULL
            END
        ) STORED
        AFTER status,
    ADD UNIQUE KEY uq_claims_active_claimant_per_report (found_report_id, active_claimant_id),
    ADD UNIQUE KEY uq_claim_id_claimant (claim_id, claimant_id);

-- Claimant replies to an administrator's request for more information are retained
-- instead of overwriting the original private submission.
CREATE TABLE claimant_responses (
    response_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    claim_id BIGINT UNSIGNED NOT NULL,
    claimant_id BIGINT UNSIGNED NOT NULL,
    response_text TEXT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (response_id),
    KEY ix_claimant_responses_timeline (claim_id, created_at, response_id),
    CONSTRAINT fk_claimant_responses_claimant
        FOREIGN KEY (claim_id, claimant_id)
        REFERENCES claims (claim_id, claimant_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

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

-- University affiliation, private identifiers, staff assignments, and demonstration-safe locations.

ALTER TABLE users
    ADD COLUMN university_id VARCHAR(64) NULL AFTER display_name,
    ADD COLUMN affiliation_type VARCHAR(24) NOT NULL DEFAULT 'STUDENT' AFTER university_id,
    ADD COLUMN department VARCHAR(160) NULL AFTER affiliation_type,
    ADD COLUMN verification_note VARCHAR(500) NULL AFTER affiliation_status,
    ADD COLUMN verified_by BIGINT UNSIGNED NULL AFTER verification_note,
    ADD COLUMN verified_at DATETIME(6) NULL AFTER verified_by,
    ADD UNIQUE KEY uq_users_university_id (university_id),
    ADD CONSTRAINT chk_users_affiliation_type
        CHECK (affiliation_type IN ('STUDENT', 'TEACHER', 'STAFF', 'OTHER')),
    ADD CONSTRAINT fk_users_verified_by
        FOREIGN KEY (verified_by) REFERENCES users (user_id) ON DELETE RESTRICT;

ALTER TABLE campus_locations
    ADD COLUMN verification_status VARCHAR(16) NOT NULL DEFAULT 'UNVERIFIED' AFTER building_name,
    ADD COLUMN notes VARCHAR(500) NULL AFTER verification_status,
    ADD CONSTRAINT chk_campus_location_verification
        CHECK (verification_status IN ('VERIFIED', 'UNVERIFIED', 'PENDING'));

ALTER TABLE found_report_details
    ADD COLUMN is_valuable BOOLEAN NOT NULL DEFAULT FALSE AFTER found_item_status;

CREATE TABLE staff_storage_locations (
    user_id BIGINT UNSIGNED NOT NULL,
    storage_location_id BIGINT UNSIGNED NOT NULL,
    assigned_by BIGINT UNSIGNED NULL,
    assigned_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (user_id, storage_location_id),
    KEY ix_staff_storage_location (storage_location_id, user_id),
    CONSTRAINT fk_staff_location_user
        FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT fk_staff_location_storage
        FOREIGN KEY (storage_location_id) REFERENCES storage_locations (storage_location_id) ON DELETE RESTRICT,
    CONSTRAINT fk_staff_location_assigner
        FOREIGN KEY (assigned_by) REFERENCES users (user_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

-- Generic campus areas. They are deliberately marked UNVERIFIED until an administrator
-- confirms the official NUIST name or a designated collection point.
INSERT INTO campus_locations (location_code, display_name, building_name, verification_status, notes) VALUES
    ('DEMO_LIBRARY', 'Main Library (demonstration location)', 'Library', 'UNVERIFIED',
     'Generic campus area; confirm the official building name and collection point with the university.'),
    ('DEMO_TEACHING_A', 'Teaching Building A (demonstration location)', 'Teaching Building A', 'UNVERIFIED',
     'Generic teaching-building placeholder; confirm the official name before publishing campus guidance.'),
    ('DEMO_TEACHING_B', 'Teaching Building B (demonstration location)', 'Teaching Building B', 'UNVERIFIED',
     'Generic teaching-building placeholder; confirm the official name before publishing campus guidance.'),
    ('DEMO_DORMITORY', 'Student Dormitory Area (demonstration location)', 'Dormitory area', 'UNVERIFIED',
     'Generic residential area; confirm the official dormitory/area name.'),
    ('DEMO_CANTEEN', 'Campus Canteen (demonstration location)', 'Dining hall', 'UNVERIFIED',
     'Generic dining location; confirm the official canteen name and opening hours.'),
    ('DEMO_SPORTS', 'Sports Field and Gym (demonstration location)', 'Sports facilities', 'UNVERIFIED',
     'Generic sports area; confirm the official facility name.'),
    ('DEMO_MAIN_GATE', 'Main Campus Entrance (demonstration location)', 'Campus entrance', 'UNVERIFIED',
     'Generic campus entrance; confirm the official gate name.'),
    ('DEMO_ADMIN', 'Administration Building (demonstration location)', 'Administration', 'UNVERIFIED',
     'Generic administrative area; confirm the official office and public hours.'),
    ('DEMO_PROPERTY_DESK', 'Campus Property Desk (demonstration location)', 'Property desk', 'UNVERIFIED',
     'Demonstration collection point only. Do not describe it as an official lost-and-found office without confirmation.'),
    ('DEMO_SELF_SERVICE', 'Self-Service Collection Point (demonstration location)', 'Unattended point', 'UNVERIFIED',
     'Demonstration arrangement only; confirm whether an unattended collection point is authorised.');

INSERT INTO storage_locations (location_code, display_name, campus_location_id) VALUES
    ('DEMO_STORAGE_LIBRARY', 'Library property cabinet (demonstration)',
        (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_LIBRARY')),
    ('DEMO_STORAGE_PROPERTY', 'Campus property desk storage (demonstration)',
        (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_PROPERTY_DESK')),
    ('DEMO_STORAGE_SELF_SERVICE', 'Self-service shelf (demonstration)',
        (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_SELF_SERVICE'));

INSERT INTO system_settings (setting_key, setting_value) VALUES
    ('safekeeping.valuable_guidance',
     'If you have found a valuable item, please contact the university police station or designated university staff to confirm the appropriate safekeeping procedure before depositing it. The exact registration and collection arrangements may vary.'),
    ('safekeeping.contact_instructions',
     'Contact the designated campus property desk or university staff before depositing valuable items. This is a demonstration configuration; confirm the official procedure with the university.')
ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value);

-- Reliability hardening for matching, notifications, and moderation-safe defaults.
-- 1. Notifications get an idempotency key unique per recipient so retries and
--    repeated recomputation cannot create duplicate inbox records.
-- 2. Only one current snapshot may exist for a lost/found pair and algorithm version.
-- 3. Matching becomes characteristic-aware with calibrated supporting weights.
-- 4. Legacy snapshots from the previous scorer are retired and reconciled by the app.

ALTER TABLE notifications
    ADD COLUMN dedupe_key VARCHAR(191) NULL AFTER suggestion_id,
    ADD UNIQUE KEY uq_notifications_recipient_dedupe (recipient_id, dedupe_key);

INSERT INTO match_factor_types (factor_code, display_name)
VALUES ('CHARACTERISTICS', 'Shared item characteristics')
ON DUPLICATE KEY UPDATE display_name = VALUES(display_name);

INSERT INTO system_settings (setting_key, setting_value) VALUES
    ('matching.weight.characteristics', '20')
ON DUPLICATE KEY UPDATE setting_key = setting_key;

UPDATE system_settings SET setting_value = 'rules-v2'
WHERE setting_key = 'matching.algorithm_version';

UPDATE system_settings SET setting_value = '30'
WHERE setting_key = 'matching.weight.category';
UPDATE system_settings SET setting_value = '20'
WHERE setting_key = 'matching.weight.name';
UPDATE system_settings SET setting_value = '20'
WHERE setting_key = 'matching.weight.description';
UPDATE system_settings SET setting_value = '20'
WHERE setting_key = 'matching.weight.characteristics';
UPDATE system_settings SET setting_value = '5'
WHERE setting_key = 'matching.weight.date';
UPDATE system_settings SET setting_value = '5'
WHERE setting_key = 'matching.weight.location';

INSERT INTO system_settings (setting_key, setting_value) VALUES
    ('matching.reconciled_version', '')
ON DUPLICATE KEY UPDATE setting_key = setting_key;

-- Retire snapshots created by the old scorer or already below the visible threshold.
UPDATE match_suggestions
SET current_snapshot = FALSE
WHERE current_snapshot = TRUE
  AND (
      algorithm_version <> 'rules-v2'
      OR score_snapshot < (
          SELECT CAST(setting_value AS DECIMAL(5, 2))
          FROM system_settings
          WHERE setting_key = 'matching.minimum_score'
      )
  );

-- Defensive cleanup in case a database already contains duplicate current snapshots.
UPDATE match_suggestions ms
JOIN (
    SELECT lost_report_id, found_report_id, algorithm_version, MAX(suggestion_id) AS keep_id
    FROM match_suggestions
    WHERE current_snapshot = TRUE
    GROUP BY lost_report_id, found_report_id, algorithm_version
    HAVING COUNT(*) > 1
) duplicates
  ON duplicates.lost_report_id = ms.lost_report_id
 AND duplicates.found_report_id = ms.found_report_id
 AND duplicates.algorithm_version = ms.algorithm_version
SET ms.current_snapshot = FALSE
WHERE ms.current_snapshot = TRUE
  AND ms.suggestion_id <> duplicates.keep_id;

ALTER TABLE match_suggestions
    ADD COLUMN current_pair_key VARCHAR(160)
        GENERATED ALWAYS AS (
            CASE WHEN current_snapshot THEN
                CONCAT(lost_report_id, ':', found_report_id, ':', algorithm_version)
            ELSE NULL END
        ) STORED AFTER current_snapshot,
    ADD UNIQUE KEY uq_match_current_pair (current_pair_key);

-- Visual and contextual matching: compare actual photo content as a weighted
-- factor, keep weights calibrated, and retire snapshots from the old scorer.

INSERT INTO match_factor_types (factor_code, display_name)
VALUES ('IMAGE', 'Photo similarity')
ON DUPLICATE KEY UPDATE display_name = VALUES(display_name);

INSERT INTO system_settings (setting_key, setting_value) VALUES
    ('matching.weight.image', '30')
ON DUPLICATE KEY UPDATE setting_key = setting_key;

UPDATE system_settings SET setting_value = '15'
WHERE setting_key = 'matching.weight.category';
UPDATE system_settings SET setting_value = '15'
WHERE setting_key = 'matching.weight.name';
UPDATE system_settings SET setting_value = '15'
WHERE setting_key = 'matching.weight.description';
UPDATE system_settings SET setting_value = '15'
WHERE setting_key = 'matching.weight.characteristics';
UPDATE system_settings SET setting_value = '5'
WHERE setting_key = 'matching.weight.date';
UPDATE system_settings SET setting_value = '5'
WHERE setting_key = 'matching.weight.location';

UPDATE system_settings SET setting_value = 'rules-v3'
WHERE setting_key = 'matching.algorithm_version';

-- Retire snapshots created by the older text-only scorer or already below the
-- visible threshold. The application reconciles current reports on startup.
UPDATE match_suggestions
SET current_snapshot = FALSE
WHERE current_snapshot = TRUE
  AND (
      algorithm_version <> 'rules-v3'
      OR score_snapshot < (
          SELECT CAST(setting_value AS DECIMAL(5, 2))
          FROM system_settings
          WHERE setting_key = 'matching.minimum_score'
      )
  );

-- Distinguish genuine user uploads from system-created default placeholder rows.
-- Existing item_images rows were all created by user uploads, so they inherit
-- USER_UPLOAD and remain eligible for matching without a data rewrite.
-- A NONE origin is represented by the absence of a display image row and is
-- derived in report responses rather than stored.

ALTER TABLE item_images
    ADD COLUMN image_origin VARCHAR(20) NOT NULL DEFAULT 'USER_UPLOAD' AFTER uploaded_by,
    ADD KEY ix_item_images_report_origin (report_id, image_origin, uploaded_at),
    ADD CONSTRAINT chk_item_image_origin
        CHECK (image_origin IN ('USER_UPLOAD', 'DEFAULT'));

-- Reporters may not remember where an item was lost or found.
-- An unknown location is stored explicitly: the report has no campus location
-- reference and no description text, so matching must not treat it as a place.
ALTER TABLE item_reports
    ADD COLUMN event_location_unknown BOOLEAN NOT NULL DEFAULT FALSE AFTER event_location_id,
    MODIFY COLUMN event_location_description VARCHAR(200) NULL,
    ADD CONSTRAINT chk_reports_event_location
        CHECK (
            (event_location_unknown = FALSE
                AND event_location_description IS NOT NULL
                AND CHAR_LENGTH(TRIM(event_location_description)) > 0)
            OR (event_location_unknown = TRUE
                AND event_location_id IS NULL
                AND event_location_description IS NULL)
        );

-- Claimants accept a versioned declaration before a claim is submitted.
-- The accepted statement, typed signature, identity and timestamp are stored
-- with the claim and can be reviewed by administrators.
CREATE TABLE claim_declarations (
    declaration_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    claim_id BIGINT UNSIGNED NOT NULL,
    claimant_id BIGINT UNSIGNED NOT NULL,
    declaration_version VARCHAR(32) NOT NULL,
    declaration_text TEXT NOT NULL,
    typed_signature VARCHAR(160) NOT NULL,
    accepted_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (declaration_id),
    UNIQUE KEY uq_claim_declarations_claim (claim_id),
    KEY ix_claim_declarations_claimant (claimant_id, accepted_at),
    CONSTRAINT fk_claim_declarations_claim
        FOREIGN KEY (claim_id, claimant_id)
        REFERENCES claims (claim_id, claimant_id) ON DELETE RESTRICT,
    CONSTRAINT chk_claim_declarations_signature
        CHECK (CHAR_LENGTH(TRIM(typed_signature)) > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_ci;

-- Each custody event records the state it replaced so the physical history of
-- an item can be audited as previous -> new without reconstructing it later.
ALTER TABLE custody_events
    ADD COLUMN previous_arrangement_id BIGINT UNSIGNED NULL AFTER arrangement_id,
    ADD COLUMN previous_storage_location_id BIGINT UNSIGNED NULL AFTER storage_location_id,
    ADD COLUMN previous_custodian_user_id BIGINT UNSIGNED NULL AFTER custodian_user_id,
    ADD KEY ix_custody_previous_arrangement (previous_arrangement_id),
    ADD KEY ix_custody_previous_location (previous_storage_location_id),
    ADD KEY ix_custody_previous_custodian (previous_custodian_user_id),
    ADD CONSTRAINT fk_custody_previous_arrangement
        FOREIGN KEY (previous_arrangement_id)
        REFERENCES storage_arrangements (arrangement_id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_custody_previous_location
        FOREIGN KEY (previous_storage_location_id)
        REFERENCES storage_locations (storage_location_id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_custody_previous_custodian
        FOREIGN KEY (previous_custodian_user_id)
        REFERENCES users (user_id) ON DELETE RESTRICT;

-- Backfill the previous state for custody events recorded before this migration.
UPDATE custody_events ce
JOIN (
    SELECT custody_event_id,
           LAG(arrangement_id) OVER (
               PARTITION BY found_report_id ORDER BY occurred_at, custody_event_id
           ) AS prev_arrangement_id,
           LAG(storage_location_id) OVER (
               PARTITION BY found_report_id ORDER BY occurred_at, custody_event_id
           ) AS prev_storage_location_id,
           LAG(custodian_user_id) OVER (
               PARTITION BY found_report_id ORDER BY occurred_at, custody_event_id
           ) AS prev_custodian_user_id
    FROM custody_events
) history ON history.custody_event_id = ce.custody_event_id
SET ce.previous_arrangement_id = history.prev_arrangement_id,
    ce.previous_storage_location_id = history.prev_storage_location_id,
    ce.previous_custodian_user_id = history.prev_custodian_user_id
WHERE history.prev_arrangement_id IS NOT NULL
   OR history.prev_storage_location_id IS NOT NULL
   OR history.prev_custodian_user_id IS NOT NULL;

-- Replace artificial sample-data wording with natural, professional text on
-- databases that already contain the opt-in sample rows. User-created rows are
-- outside the reserved sample identifier ranges and are left untouched.

UPDATE users
SET verification_note = CASE user_id
    WHEN 9001 THEN 'Campus Services staff account.'
    WHEN 9002 THEN 'Campus Property Desk staff account.'
    WHEN 9003 THEN 'School of Computer Science faculty account.'
    WHEN 9004 THEN 'Software Engineering student account.'
    WHEN 9005 THEN 'Student ID submitted; awaiting verification.'
    WHEN 9006 THEN 'Account suspended pending review.'
    ELSE verification_note
END
WHERE user_id BETWEEN 9001 AND 9099
  AND (verification_note LIKE '%demonstration%' OR verification_note LIKE '%not a real person%');

UPDATE campus_locations
SET display_name = TRIM(REPLACE(display_name, '(demonstration location)', '')),
    notes = CASE location_code
        WHEN 'DEMO_LIBRARY' THEN 'Main campus library.'
        WHEN 'DEMO_TEACHING_A' THEN 'Teaching building on the main campus.'
        WHEN 'DEMO_TEACHING_B' THEN 'Teaching building with computer labs.'
        WHEN 'DEMO_DORMITORY' THEN 'Student residence area.'
        WHEN 'DEMO_CANTEEN' THEN 'Campus dining hall.'
        WHEN 'DEMO_SPORTS' THEN 'Sports field and gym.'
        WHEN 'DEMO_MAIN_GATE' THEN 'Main entrance to the campus.'
        WHEN 'DEMO_ADMIN' THEN 'Administration offices.'
        WHEN 'DEMO_PROPERTY_DESK' THEN 'Campus property desk for lost and found items.'
        WHEN 'DEMO_SELF_SERVICE' THEN 'Unattended collection point.'
        ELSE notes
    END
WHERE location_code IN (
    'DEMO_LIBRARY', 'DEMO_TEACHING_A', 'DEMO_TEACHING_B', 'DEMO_DORMITORY',
    'DEMO_CANTEEN', 'DEMO_SPORTS', 'DEMO_MAIN_GATE', 'DEMO_ADMIN',
    'DEMO_PROPERTY_DESK', 'DEMO_SELF_SERVICE'
);

UPDATE storage_locations
SET display_name = TRIM(REPLACE(display_name, '(demonstration)', ''))
WHERE location_code IN (
    'DEMO_STORAGE_LIBRARY', 'DEMO_STORAGE_PROPERTY', 'DEMO_STORAGE_SELF_SERVICE'
);

UPDATE system_settings
SET setting_value = 'Contact the designated campus property desk or university staff before depositing valuable items, and confirm the current collection procedure with the university.'
WHERE setting_key = 'safekeeping.contact_instructions'
  AND setting_value LIKE '%demonstration%';

UPDATE item_reports
SET public_description = CASE report_id
    WHEN 8004 THEN 'Small brown card holder with a campus card and a public-transport card. Held at the Main Library storage cabinet.'
    WHEN 8006 THEN 'Plain black folding umbrella with a wooden handle. Deposited at the Campus Property Desk storage room.'
    WHEN 8010 THEN 'White wireless earbuds in a small charging case. Flagged as potentially valuable and awaiting moderation.'
    WHEN 8011 THEN 'Grey hoodie with a small faculty logo on the chest. Left in the changing area.'
    WHEN 8014 THEN 'Black leather wallet with a clear ID slot. Flagged as potentially valuable and held at the Campus Property Desk.'
    WHEN 8016 THEN 'Silver USB drive labelled with a small blue sticker. Deposited at the Campus Property Desk and returned after verification.'
    WHEN 8017 THEN 'Silver USB drive with a blue sticker. Contains draft thesis files. Recovered after collection at the Campus Property Desk.'
    WHEN 8020 THEN 'Black scientific calculator with a sliding cover. Flagged as potentially valuable and deposited at the Campus Property Desk.'
    WHEN 8022 THEN 'Brown leather wallet with a bus pass and a library receipt. Recovered after collection at the Main Library.'
    ELSE public_description
END
WHERE report_id BETWEEN 8001 AND 8099;

UPDATE lost_report_details
SET private_identifiers = CASE report_id
    WHEN 8001 THEN 'Green notebook and a blue laptop sticker.'
    WHEN 8003 THEN 'Campus card and a blue sticker on the back.'
    WHEN 8005 THEN 'Lock-screen photo of a mountain.'
    WHEN 8008 THEN 'Tag number starts with 4.'
    WHEN 8009 THEN 'Name written inside the front cover.'
    WHEN 8011 THEN 'Faculty logo stitched on the chest.'
    WHEN 8015 THEN 'Bank card in the middle slot.'
    WHEN 8017 THEN 'Thesis folder named draft-final.'
    WHEN 8022 THEN 'Library receipt dated last month.'
    ELSE private_identifiers
END
WHERE report_id BETWEEN 8001 AND 8099
  AND private_identifiers LIKE 'DEMO PRIVATE:%';

UPDATE found_report_details
SET private_identifiers = CASE report_id
    WHEN 8002 THEN 'Green notebook and a blue laptop sticker.'
    WHEN 8004 THEN 'Campus card and a blue sticker on the back.'
    WHEN 8006 THEN 'Wooden handle, no name tag.'
    WHEN 8007 THEN 'Handwritten letter on the case label.'
    WHEN 8010 THEN 'Charging case has a small scratch.'
    WHEN 8012 THEN 'Travel stickers include a mountain.'
    WHEN 8014 THEN 'ID slot contains a campus card.'
    WHEN 8016 THEN 'Blue sticker with initials.'
    WHEN 8018 THEN 'Small ink mark on the left cuff.'
    WHEN 8020 THEN 'Initials scratched on the back.'
    WHEN 8021 THEN 'Library receipt inside the note compartment.'
    ELSE private_identifiers
END
WHERE report_id BETWEEN 8001 AND 8099
  AND private_identifiers LIKE 'DEMO PRIVATE:%';

UPDATE report_status_history
SET reason = CASE reason
    WHEN 'Demonstration report submitted.' THEN 'Report submitted.'
    WHEN 'Demonstration moderation started.' THEN 'Moderation review started.'
    WHEN 'Demonstration moderation approved.' THEN 'Report checked and published.'
    WHEN 'Demonstration rejection: public description needs a clearer item identifier.'
        THEN 'Public description needs a clearer item identifier.'
    ELSE reason
END
WHERE report_id BETWEEN 8001 AND 8099;

UPDATE lost_recovery_history
SET reason = 'Recovered after a completed handover.'
WHERE lost_report_id BETWEEN 8001 AND 8099
  AND reason = 'Recovered through a completed demonstration handover.';

UPDATE item_state_history
SET reason = CASE reason
    WHEN 'Demonstration found report submitted.' THEN 'Found report submitted.'
    WHEN 'Demonstration item checked in.' THEN 'Item checked in and stored.'
    WHEN 'Demonstration claim approved.' THEN 'Claim approved.'
    WHEN 'Demonstration handover completed.' THEN 'Handover completed.'
    ELSE reason
END
WHERE found_report_id BETWEEN 8001 AND 8099;

UPDATE custody_events
SET notes = REPLACE(
    REPLACE(notes,
        'the demonstration library storage point',
        'the Main Library storage cabinet'),
    'the demonstration property desk',
    'the Campus Property Desk storage room')
WHERE found_report_id BETWEEN 8001 AND 8099
  AND notes LIKE '%demonstration%';

UPDATE claims
SET private_submission = REPLACE(private_submission, 'DEMO PRIVATE CLAIM: ', '')
WHERE claim_id BETWEEN 6001 AND 6099
  AND private_submission LIKE 'DEMO PRIVATE CLAIM:%';

UPDATE claimant_responses
SET response_text = REPLACE(response_text, 'DEMO PRIVATE RESPONSE: ', '')
WHERE claim_id BETWEEN 6001 AND 6099
  AND response_text LIKE 'DEMO PRIVATE RESPONSE:%';

UPDATE claim_status_history
SET decision_reason = CASE decision_reason
    WHEN 'Demonstration claim submitted.' THEN 'Claim submitted.'
    WHEN 'Demonstration evidence review started.' THEN 'Evidence review started.'
    ELSE decision_reason
END
WHERE claim_id BETWEEN 6001 AND 6099;

UPDATE handover_records
SET collection_instructions = REPLACE(
        REPLACE(collection_instructions,
            'the demonstration property desk',
            'the Campus Property Desk'),
        'the demonstration library storage point',
        'the Main Library storage cabinet'),
    completion_notes = REPLACE(completion_notes, 'Demonstration handover', 'Handover')
WHERE handover_id BETWEEN 5001 AND 5099;

UPDATE handover_status_history
SET reason = CASE reason
    WHEN 'Demonstration handover scheduled.' THEN 'Handover scheduled.'
    WHEN 'Demonstration handover completed.' THEN 'Handover completed.'
    ELSE reason
END
WHERE handover_id BETWEEN 5001 AND 5099;

UPDATE notifications
SET body = REPLACE(body, 'Demonstration rejection: ', '')
WHERE notification_id BETWEEN 3001 AND 3099
  AND body LIKE '%Demonstration rejection:%';

UPDATE audit_logs
SET event_summary = REPLACE(
    REPLACE(
        REPLACE(
            REPLACE(
                REPLACE(
                    REPLACE(
                        REPLACE(event_summary,
                            'Demonstration staff', 'Staff'),
                        'Demonstration teacher', 'Teacher'),
                    'Demonstration student', 'Student'),
                'Demonstration report', 'Report'),
            'Demonstration match', 'Possible match'),
        'Demonstration claim', 'Claim'),
    'Demonstration handover', 'Handover')
WHERE actor_id BETWEEN 9001 AND 9099
  AND event_summary LIKE 'Demonstration%';

-- Record the accepted declaration for the sample claims created with the
-- versioned declaration text, since those claims predate migration V14.
INSERT INTO claim_declarations (
    claim_id, claimant_id, declaration_version, declaration_text,
    typed_signature, accepted_at
)
SELECT c.claim_id,
       c.claimant_id,
       '2026-12-v1',
       'I declare that the item described in this found-item report belongs to me, and that the information I have provided in this claim is true and accurate to the best of my knowledge.

I understand that I am responsible for the accuracy of the ownership details and evidence I submit. Providing false or misleading information may lead to the claim being rejected and may be referred under the university''s student or staff conduct procedures.

I acknowledge that the university will review this claim and that a match suggestion or claim approval does not transfer ownership of the item.

If this claim is approved, I agree to collect the item in person at the arranged handover, to present valid identification when asked, and to follow the collection and safekeeping instructions given by university staff.

I understand that this claim, the details I provided, my typed signature below, and the eventual handover (if any) will be recorded and retained by the university for the administration of the lost and found service.',
       u.display_name,
       c.created_at
FROM claims c
JOIN users u ON u.user_id = c.claimant_id
WHERE c.claim_id BETWEEN 6001 AND 6099
  AND c.claimant_id IN (9004, 9005)
  AND c.found_report_id BETWEEN 8001 AND 8099
  AND NOT EXISTS (
      SELECT 1 FROM claim_declarations d WHERE d.claim_id = c.claim_id
  );

-- Invalidate existing JWTs immediately after suspension or role changes, and
-- track automatic report expiry warnings without changing existing report rows.

ALTER TABLE users
    ADD COLUMN auth_version INT UNSIGNED NOT NULL DEFAULT 0 AFTER account_status;

ALTER TABLE item_reports
    ADD COLUMN expiry_warning_sent_at DATETIME(6) NULL AFTER expires_at,
    ADD KEY ix_reports_expiry (publication_status, expires_at);
