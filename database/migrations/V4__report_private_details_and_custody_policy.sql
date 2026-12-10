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
