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
