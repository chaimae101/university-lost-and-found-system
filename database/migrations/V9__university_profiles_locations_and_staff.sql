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
