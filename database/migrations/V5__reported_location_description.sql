-- Preserve the reporter's location wording even when the campus has not
-- configured a matching canonical location record yet.
ALTER TABLE item_reports
    ADD COLUMN event_location_description VARCHAR(200) NOT NULL DEFAULT 'Not specified'
        AFTER event_location_id,
    DROP INDEX ft_reports_public_text,
    ADD FULLTEXT KEY ft_reports_public_text (title, public_description, event_location_description);
