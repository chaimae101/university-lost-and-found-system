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
