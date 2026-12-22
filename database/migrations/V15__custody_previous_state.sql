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
