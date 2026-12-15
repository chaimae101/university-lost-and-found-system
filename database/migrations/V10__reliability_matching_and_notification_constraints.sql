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
