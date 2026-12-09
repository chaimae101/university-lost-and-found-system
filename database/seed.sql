-- Generated snapshot from migrations/V2__reference_data.sql; edit the migration, then regenerate.

-- Reference data only. No user accounts, passwords, or fake item reports.

INSERT INTO roles (role_code, display_name) VALUES
    ('USER', 'Registered User'),
    ('STAFF', 'Designated Staff'),
    ('ADMIN', 'Administrator');

INSERT INTO categories (category_code, display_name) VALUES
    ('ELECTRONICS', 'Electronics'),
    ('CLOTHING', 'Clothing and accessories'),
    ('BAGS', 'Bags'),
    ('DOCUMENTS', 'Documents and cards'),
    ('KEYS', 'Keys'),
    ('OTHER', 'Other');

INSERT INTO storage_arrangements (
    arrangement_code,
    display_name,
    instructions,
    requires_custodian,
    requires_storage_location
) VALUES
    (
        'FINDER_HELD',
        'Finder-held (temporary)',
        'The finder keeps the item temporarily and records any later transfer or release.',
        TRUE,
        FALSE
    ),
    (
        'UNATTENDED_COLLECTION_POINT',
        'Unattended self-service collection point',
        'The item is placed at a configured collection point. Do not assume a staff custodian.',
        FALSE,
        TRUE
    ),
    (
        'DESIGNATED_OFFICE',
        'Designated office or authorized storage',
        'The item is held at a configured office or storage location by an authorized custodian.',
        TRUE,
        TRUE
    );

INSERT INTO match_factor_types (factor_code, display_name) VALUES
    ('CATEGORY', 'Category agreement'),
    ('NAME', 'Item name similarity'),
    ('DESCRIPTION', 'Public description keyword overlap'),
    ('DATE', 'Date proximity'),
    ('LOCATION', 'Location similarity');

INSERT INTO system_settings (setting_key, setting_value) VALUES
    ('matching.algorithm_version', 'rules-v1'),
    ('matching.weight.category', '30'),
    ('matching.weight.name', '25'),
    ('matching.weight.description', '20'),
    ('matching.weight.date', '15'),
    ('matching.weight.location', '10'),
    ('reports.default_expiry_days', '90'),
    ('reports.expiry_warning_days', '7');

INSERT INTO admin_bootstrap_state (singleton_id, completed_at, completed_by)
VALUES (1, NULL, NULL);
