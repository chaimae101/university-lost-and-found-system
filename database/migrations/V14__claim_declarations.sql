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
