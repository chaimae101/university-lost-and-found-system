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
