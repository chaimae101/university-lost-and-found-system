-- Sample data for the University Lost and Found system.
--
-- This file is intentionally NOT part of the Flyway migrations. Apply it only to a
-- disposable local or test database (see README / docs/DEMO_DATA.md).
--
-- Every row uses a reserved high identifier range:
--   users 9001-9099, reports 8001-8099, matches 7001-7099,
--   claims 6001-6099, handovers 5001-5099, notifications 3001-3099.
-- The script is idempotent: it deletes only those ranges and recreates them.
--
-- Sample credentials (bcrypt hashes below): every account uses the same sample
-- password. These are NOT production credentials and must never be reused outside
-- the disposable local database.
--
-- Sample password: DemoPass!2026
--
-- | Email                            | Role        | Affiliation | Status    |
-- |----------------------------------|-------------|-------------|-----------|
-- | demo.admin@demo.lostfound.test   | ADMIN+USER  | STAFF       | ACTIVE    |
-- | demo.staff@demo.lostfound.test   | STAFF+USER  | STAFF       | ACTIVE    |
-- | demo.teacher@demo.lostfound.test | USER        | TEACHER     | ACTIVE    |
-- | demo.student@demo.lostfound.test | USER        | STUDENT     | ACTIVE    |
-- | demo.student2@demo.lostfound.test| USER        | STUDENT     | ACTIVE    |
-- | demo.suspended@demo.lostfound.test| USER       | STUDENT     | SUSPENDED |

-- ---------------------------------------------------------------------------
-- Remove a previous run of the sample data (child rows first).
-- ---------------------------------------------------------------------------
DELETE FROM notifications
WHERE recipient_id BETWEEN 9001 AND 9099
   OR report_id BETWEEN 8001 AND 8099
   OR claim_id BETWEEN 6001 AND 6099
   OR suggestion_id BETWEEN 7001 AND 7099;

DELETE FROM match_review_history
WHERE suggestion_id BETWEEN 7001 AND 7099 OR changed_by BETWEEN 9001 AND 9099;

DELETE FROM match_dismissals
WHERE suggestion_id BETWEEN 7001 AND 7099 OR user_id BETWEEN 9001 AND 9099;

DELETE FROM match_factors WHERE suggestion_id BETWEEN 7001 AND 7099;

DELETE FROM handover_status_history
WHERE handover_id BETWEEN 5001 AND 5099 OR changed_by BETWEEN 9001 AND 9099;

DELETE FROM handover_records
WHERE handover_id BETWEEN 5001 AND 5099
   OR found_report_id BETWEEN 8001 AND 8099
   OR claim_id BETWEEN 6001 AND 6099
   OR recorded_by BETWEEN 9001 AND 9099;

DELETE FROM claimant_responses
WHERE claim_id BETWEEN 6001 AND 6099 OR claimant_id BETWEEN 9001 AND 9099;

DELETE FROM claim_evidence
WHERE claim_id BETWEEN 6001 AND 6099 OR uploaded_by BETWEEN 9001 AND 9099;

DELETE FROM claim_status_history
WHERE claim_id BETWEEN 6001 AND 6099 OR changed_by BETWEEN 9001 AND 9099;

DELETE FROM claim_declarations
WHERE claim_id BETWEEN 6001 AND 6099 OR claimant_id BETWEEN 9001 AND 9099;

DELETE FROM claims
WHERE claim_id BETWEEN 6001 AND 6099
   OR claimant_id BETWEEN 9001 AND 9099
   OR found_report_id BETWEEN 8001 AND 8099;

DELETE FROM custody_events
WHERE found_report_id BETWEEN 8001 AND 8099
   OR custodian_user_id BETWEEN 9001 AND 9099
   OR recorded_by BETWEEN 9001 AND 9099;

DELETE FROM item_state_history
WHERE found_report_id BETWEEN 8001 AND 8099 OR changed_by BETWEEN 9001 AND 9099;

DELETE FROM lost_recovery_history
WHERE lost_report_id BETWEEN 8001 AND 8099 OR changed_by BETWEEN 9001 AND 9099;

DELETE FROM report_status_history
WHERE report_id BETWEEN 8001 AND 8099 OR changed_by BETWEEN 9001 AND 9099;

DELETE FROM item_images
WHERE report_id BETWEEN 8001 AND 8099 OR uploaded_by BETWEEN 9001 AND 9099;

DELETE FROM match_suggestions
WHERE suggestion_id BETWEEN 7001 AND 7099
   OR lost_report_id BETWEEN 8001 AND 8099
   OR found_report_id BETWEEN 8001 AND 8099;

DELETE FROM found_report_details WHERE report_id BETWEEN 8001 AND 8099;
DELETE FROM lost_report_details WHERE report_id BETWEEN 8001 AND 8099;

DELETE FROM item_reports
WHERE report_id BETWEEN 8001 AND 8099 OR reporter_id BETWEEN 9001 AND 9099;

UPDATE users SET verified_by = NULL WHERE verified_by BETWEEN 9001 AND 9099;
UPDATE system_settings SET updated_by = NULL WHERE updated_by BETWEEN 9001 AND 9099;
UPDATE admin_bootstrap_state
SET completed_at = NULL, completed_by = NULL
WHERE completed_by BETWEEN 9001 AND 9099;

DELETE FROM staff_storage_locations
WHERE user_id BETWEEN 9001 AND 9099 OR assigned_by BETWEEN 9001 AND 9099;

DELETE FROM user_roles
WHERE user_id BETWEEN 9001 AND 9099 OR assigned_by BETWEEN 9001 AND 9099;

DELETE FROM audit_logs
WHERE actor_id BETWEEN 9001 AND 9099
   OR resource_id BETWEEN 8001 AND 8099
   OR resource_id BETWEEN 7001 AND 7099
   OR resource_id BETWEEN 6001 AND 6099
   OR resource_id BETWEEN 5001 AND 5099;

DELETE FROM revoked_tokens WHERE user_id BETWEEN 9001 AND 9099;

DELETE FROM users WHERE user_id BETWEEN 9001 AND 9099;

-- ---------------------------------------------------------------------------
-- Sample accounts for local development and testing. All hashes are bcrypt(12) of DemoPass!2026.
-- ---------------------------------------------------------------------------
INSERT INTO users (
    user_id, email, password_hash, display_name, university_id, affiliation_type,
    department, affiliation_status, verification_note, verified_by, verified_at,
    account_status, created_at
) VALUES
    (9001, 'demo.admin@demo.lostfound.test',
     '$2b$12$gZO2HyE90RnvPkN1hMfsXOFPlaCaQf7ci.QwVZTfOdglz0TxgBekC',
     'Demo Administrator', 'DEMO-ADMIN-001', 'STAFF', 'Campus Services',
     'VERIFIED', 'Campus Services staff account.', NULL, NULL,
     'ACTIVE', DATE_SUB(NOW(6), INTERVAL 75 DAY)),
    (9002, 'demo.staff@demo.lostfound.test',
     '$2b$12$/PnNfl4uqmdc.mCuJcxTU.weiOMRML.Ip0LdEYl4riXFixgiSgZZq',
     'Demo Property Staff', 'DEMO-STAFF-001', 'STAFF', 'Campus Property Desk',
     'VERIFIED', 'Campus Property Desk staff account.', NULL, NULL,
     'ACTIVE', DATE_SUB(NOW(6), INTERVAL 74 DAY)),
    (9003, 'demo.teacher@demo.lostfound.test',
     '$2b$12$9eziQ/n.4ev3s2I2rIePT.uu3m6H/YteIqoRd6T1GY7j0uaOzbtIu',
     'Demo Teacher', 'DEMO-TEACHER-001', 'TEACHER', 'School of Computer Science',
     'VERIFIED', 'School of Computer Science faculty account.', NULL, NULL,
     'ACTIVE', DATE_SUB(NOW(6), INTERVAL 72 DAY)),
    (9004, 'demo.student@demo.lostfound.test',
     '$2b$12$apMP9CZ10fs6EOSF82TjruDdou/e9RJziX8atbTVejGt4Em6jbpEy',
     'Demo Student', 'DEMO-STUDENT-001', 'STUDENT', 'Software Engineering',
     'VERIFIED', 'Software Engineering student account.', NULL, NULL,
     'ACTIVE', DATE_SUB(NOW(6), INTERVAL 70 DAY)),
    (9005, 'demo.student2@demo.lostfound.test',
     '$2b$12$HxHcJS5DlXe8txAH/7mCquPs5LlfxWd6Smu4tXN0m2WAwAnvQZVte',
     'Demo Student Two', 'DEMO-STUDENT-002', 'STUDENT', 'Business Administration',
     'PENDING', 'Student ID submitted; awaiting verification.', NULL, NULL,
     'ACTIVE', DATE_SUB(NOW(6), INTERVAL 69 DAY)),
    (9006, 'demo.suspended@demo.lostfound.test',
     '$2b$12$My8VQp2RHXRvuwXYDHHdvuftcRXcvdC0t/NGNN0y1UYuLHdb/QFFi',
     'Demo Suspended Account', 'DEMO-STUDENT-003', 'STUDENT', 'Art and Design',
     'REJECTED', 'Account suspended pending review.', NULL, NULL,
     'SUSPENDED', DATE_SUB(NOW(6), INTERVAL 40 DAY));

UPDATE users SET verified_by = 9001, verified_at = DATE_SUB(NOW(6), INTERVAL 60 DAY)
WHERE user_id IN (9002, 9003, 9004);

UPDATE users SET verified_by = 9001, verified_at = DATE_SUB(NOW(6), INTERVAL 20 DAY)
WHERE user_id = 9006;

INSERT INTO user_roles (user_id, role_id, assigned_by, assigned_at) VALUES
    (9001, (SELECT role_id FROM roles WHERE role_code = 'USER'), NULL, DATE_SUB(NOW(6), INTERVAL 75 DAY)),
    (9001, (SELECT role_id FROM roles WHERE role_code = 'ADMIN'), NULL, DATE_SUB(NOW(6), INTERVAL 75 DAY)),
    (9002, (SELECT role_id FROM roles WHERE role_code = 'USER'), 9001, DATE_SUB(NOW(6), INTERVAL 74 DAY)),
    (9002, (SELECT role_id FROM roles WHERE role_code = 'STAFF'), 9001, DATE_SUB(NOW(6), INTERVAL 74 DAY)),
    (9003, (SELECT role_id FROM roles WHERE role_code = 'USER'), NULL, DATE_SUB(NOW(6), INTERVAL 72 DAY)),
    (9004, (SELECT role_id FROM roles WHERE role_code = 'USER'), NULL, DATE_SUB(NOW(6), INTERVAL 70 DAY)),
    (9005, (SELECT role_id FROM roles WHERE role_code = 'USER'), NULL, DATE_SUB(NOW(6), INTERVAL 69 DAY)),
    (9006, (SELECT role_id FROM roles WHERE role_code = 'USER'), NULL, DATE_SUB(NOW(6), INTERVAL 40 DAY));

-- The sample administrator replaces the one-time bootstrap for this local database.
UPDATE admin_bootstrap_state
SET completed_at = DATE_SUB(NOW(6), INTERVAL 75 DAY), completed_by = 9001
WHERE singleton_id = 1;

-- Assign the sample staff member to the storage points.
INSERT INTO staff_storage_locations (user_id, storage_location_id, assigned_by, assigned_at)
SELECT 9002, storage_location_id, 9001, DATE_SUB(NOW(6), INTERVAL 74 DAY)
FROM storage_locations
WHERE location_code IN ('DEMO_STORAGE_LIBRARY', 'DEMO_STORAGE_PROPERTY', 'DEMO_STORAGE_SELF_SERVICE');

-- ---------------------------------------------------------------------------
-- Sample reports. The campus locations are generic areas marked UNVERIFIED until confirmed.
-- ---------------------------------------------------------------------------
INSERT INTO item_reports (
    report_id, report_kind, reporter_id, category_id, event_location_id,
    event_location_description, title, public_description, occurred_at,
    publication_status, expires_at, created_at, updated_at
) VALUES
    (8001, 'LOST', 9004, (SELECT category_id FROM categories WHERE category_code = 'BAGS'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_LIBRARY'),
     'Main Library, second-floor study area',
     'Blue backpack with a laptop sleeve',
     'Navy-blue canvas backpack with a padded laptop sleeve, a small tear on the left side pocket, and a green notebook inside.',
     DATE_SUB(NOW(6), INTERVAL 46 DAY), 'PUBLISHED', DATE_ADD(NOW(6), INTERVAL 44 DAY),
     DATE_SUB(NOW(6), INTERVAL 45 DAY), DATE_SUB(NOW(6), INTERVAL 45 DAY)),
    (8002, 'FOUND', 9005, (SELECT category_id FROM categories WHERE category_code = 'BAGS'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_LIBRARY'),
     'Main Library, second-floor study area',
     'Blue backpack with a laptop sleeve',
     'Navy-blue canvas backpack found beside a study desk. A laptop sleeve and a green notebook are inside. The owner will need to describe the contents.',
     DATE_SUB(NOW(6), INTERVAL 45 DAY), 'PUBLISHED', DATE_ADD(NOW(6), INTERVAL 45 DAY),
     DATE_SUB(NOW(6), INTERVAL 44 DAY), DATE_SUB(NOW(6), INTERVAL 44 DAY)),
    (8003, 'LOST', 9004, (SELECT category_id FROM categories WHERE category_code = 'DOCUMENTS'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_LIBRARY'),
     'Library entrance',
     'Student card holder with campus card',
     'Small brown card holder containing a campus card and a public-transport card. The cards have a distinctive blue sticker on the back.',
     DATE_SUB(NOW(6), INTERVAL 37 DAY), 'PUBLISHED', DATE_ADD(NOW(6), INTERVAL 53 DAY),
     DATE_SUB(NOW(6), INTERVAL 36 DAY), DATE_SUB(NOW(6), INTERVAL 36 DAY)),
    (8004, 'FOUND', 9003, (SELECT category_id FROM categories WHERE category_code = 'DOCUMENTS'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_LIBRARY'),
     'Library entrance',
     'Student card holder with campus card',
     'Small brown card holder with a campus card and a public-transport card. Held at the Main Library storage cabinet.',
     DATE_SUB(NOW(6), INTERVAL 36 DAY), 'PUBLISHED', DATE_ADD(NOW(6), INTERVAL 54 DAY),
     DATE_SUB(NOW(6), INTERVAL 35 DAY), DATE_SUB(NOW(6), INTERVAL 35 DAY)),
    (8005, 'LOST', 9005, (SELECT category_id FROM categories WHERE category_code = 'ELECTRONICS'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_CANTEEN'),
     'Campus canteen seating area',
     'Silver smartphone with a cracked corner',
     'Silver phone in a clear case. The top-right corner of the screen protector is cracked. Lost after lunch.',
     DATE_SUB(NOW(6), INTERVAL 22 DAY), 'PUBLISHED', DATE_ADD(NOW(6), INTERVAL 68 DAY),
     DATE_SUB(NOW(6), INTERVAL 21 DAY), DATE_SUB(NOW(6), INTERVAL 21 DAY)),
    (8006, 'FOUND', 9002, (SELECT category_id FROM categories WHERE category_code = 'OTHER'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_PROPERTY_DESK'),
     'Campus property desk',
     'Black folding umbrella',
     'Plain black folding umbrella with a wooden handle. Deposited at the Campus Property Desk storage room.',
     DATE_SUB(NOW(6), INTERVAL 9 DAY), 'PUBLISHED', DATE_ADD(NOW(6), INTERVAL 81 DAY),
     DATE_SUB(NOW(6), INTERVAL 8 DAY), DATE_SUB(NOW(6), INTERVAL 8 DAY)),
    (8007, 'FOUND', 9003, (SELECT category_id FROM categories WHERE category_code = 'CLOTHING'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_TEACHING_B'),
     'Teaching Building B, room 204',
     'Prescription glasses in a brown case',
     'Thin metal-framed glasses in a brown hard case. The case has a small white label with a handwritten letter.',
     DATE_SUB(NOW(6), INTERVAL 15 DAY), 'PUBLISHED', DATE_ADD(NOW(6), INTERVAL 75 DAY),
     DATE_SUB(NOW(6), INTERVAL 14 DAY), DATE_SUB(NOW(6), INTERVAL 14 DAY)),
    (8008, 'LOST', 9004, (SELECT category_id FROM categories WHERE category_code = 'KEYS'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_DORMITORY'),
     'Dormitory area walkway',
     'Room key with a red tag',
     'Single metal room key on a red plastic tag. The tag has a faded white number.',
     DATE_SUB(NOW(6), INTERVAL 13 DAY), 'PUBLISHED', DATE_ADD(NOW(6), INTERVAL 77 DAY),
     DATE_SUB(NOW(6), INTERVAL 12 DAY), DATE_SUB(NOW(6), INTERVAL 12 DAY)),
    (8009, 'LOST', 9005, (SELECT category_id FROM categories WHERE category_code = 'OTHER'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_TEACHING_A'),
     'Teaching Building A, room 101',
     'Calculus textbook with handwritten notes',
     'Calculus textbook with a blue cover and handwritten notes in the margins.',
     DATE_SUB(NOW(6), INTERVAL 2 DAY), 'PUBLISHED', DATE_ADD(NOW(6), INTERVAL 88 DAY),
     DATE_SUB(NOW(6), INTERVAL 1 DAY), DATE_SUB(NOW(6), INTERVAL 1 DAY)),
    (8010, 'FOUND', 9005, (SELECT category_id FROM categories WHERE category_code = 'ELECTRONICS'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_SPORTS'),
     'Sports field bleachers',
     'Wireless earbuds in a charging case',
     'White wireless earbuds in a small charging case. Flagged as potentially valuable and awaiting moderation.',
     DATE_SUB(NOW(6), INTERVAL 1 DAY), 'SUBMITTED', DATE_ADD(NOW(6), INTERVAL 89 DAY),
     DATE_SUB(NOW(6), INTERVAL 6 HOUR), DATE_SUB(NOW(6), INTERVAL 6 HOUR)),
    (8011, 'LOST', 9003, (SELECT category_id FROM categories WHERE category_code = 'CLOTHING'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_SPORTS'),
     'Sports field changing area',
     'Grey hoodie with a faculty logo',
     'Grey hoodie with a small faculty logo on the chest. Left in the changing area.',
     DATE_SUB(NOW(6), INTERVAL 10 DAY), 'REJECTED', DATE_ADD(NOW(6), INTERVAL 80 DAY),
     DATE_SUB(NOW(6), INTERVAL 9 DAY), DATE_SUB(NOW(6), INTERVAL 9 DAY)),
    (8012, 'FOUND', 9004, (SELECT category_id FROM categories WHERE category_code = 'OTHER'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_CANTEEN'),
     'Campus canteen, near the water station',
     'Metal water bottle with stickers',
     'Blue metal water bottle covered in travel stickers. Found near the water station and kept by the finder temporarily.',
     DATE_SUB(NOW(6), INTERVAL 4 DAY), 'PUBLISHED', DATE_ADD(NOW(6), INTERVAL 86 DAY),
     DATE_SUB(NOW(6), INTERVAL 3 DAY), DATE_SUB(NOW(6), INTERVAL 3 DAY)),
    (8014, 'FOUND', 9003, (SELECT category_id FROM categories WHERE category_code = 'BAGS'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_CANTEEN'),
     'Campus canteen seating area',
     'Black leather wallet with an ID slot',
     'Black leather wallet with a clear ID slot. Flagged as potentially valuable and held at the Campus Property Desk.',
     DATE_SUB(NOW(6), INTERVAL 5 DAY), 'PUBLISHED', DATE_ADD(NOW(6), INTERVAL 85 DAY),
     DATE_SUB(NOW(6), INTERVAL 4 DAY), DATE_SUB(NOW(6), INTERVAL 4 DAY)),
    (8015, 'LOST', 9004, (SELECT category_id FROM categories WHERE category_code = 'BAGS'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_CANTEEN'),
     'Campus canteen seating area',
     'Black leather wallet',
     'Black leather wallet with a clear ID slot and a bank card inside. Lost during the lunch period.',
     DATE_SUB(NOW(6), INTERVAL 6 DAY), 'PUBLISHED', DATE_ADD(NOW(6), INTERVAL 84 DAY),
     DATE_SUB(NOW(6), INTERVAL 5 DAY), DATE_SUB(NOW(6), INTERVAL 5 DAY)),
    (8016, 'FOUND', 9002, (SELECT category_id FROM categories WHERE category_code = 'ELECTRONICS'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_TEACHING_B'),
     'Teaching Building B, computer lab',
     'USB drive with thesis files',
     'Silver USB drive labelled with a small blue sticker. Deposited at the Campus Property Desk and returned after verification.',
     DATE_SUB(NOW(6), INTERVAL 18 DAY), 'PUBLISHED', DATE_ADD(NOW(6), INTERVAL 72 DAY),
     DATE_SUB(NOW(6), INTERVAL 17 DAY), DATE_SUB(NOW(6), INTERVAL 17 DAY)),
    (8017, 'LOST', 9005, (SELECT category_id FROM categories WHERE category_code = 'ELECTRONICS'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_TEACHING_B'),
     'Teaching Building B, computer lab',
     'USB drive with thesis files',
     'Silver USB drive with a blue sticker. Contains draft thesis files. Recovered after collection at the Campus Property Desk.',
     DATE_SUB(NOW(6), INTERVAL 19 DAY), 'PUBLISHED', DATE_ADD(NOW(6), INTERVAL 71 DAY),
     DATE_SUB(NOW(6), INTERVAL 18 DAY), DATE_SUB(NOW(6), INTERVAL 18 DAY)),
    (8018, 'FOUND', 9003, (SELECT category_id FROM categories WHERE category_code = 'CLOTHING'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_TEACHING_A'),
     'Teaching Building A, lecture hall',
     'Denim jacket, medium',
     'Blue denim jacket, size medium, left on a chair after a lecture. Kept temporarily by the finder.',
     DATE_SUB(NOW(6), INTERVAL 12 DAY), 'PUBLISHED', DATE_ADD(NOW(6), INTERVAL 78 DAY),
     DATE_SUB(NOW(6), INTERVAL 11 DAY), DATE_SUB(NOW(6), INTERVAL 11 DAY)),
    (8020, 'FOUND', 9002, (SELECT category_id FROM categories WHERE category_code = 'ELECTRONICS'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_TEACHING_A'),
     'Teaching Building A, room 305',
     'Scientific calculator',
     'Black scientific calculator with a sliding cover. Flagged as potentially valuable and deposited at the Campus Property Desk.',
     DATE_SUB(NOW(6), INTERVAL 3 DAY), 'PUBLISHED', DATE_ADD(NOW(6), INTERVAL 87 DAY),
     DATE_SUB(NOW(6), INTERVAL 2 DAY), DATE_SUB(NOW(6), INTERVAL 2 DAY)),
    (8021, 'FOUND', 9004, (SELECT category_id FROM categories WHERE category_code = 'DOCUMENTS'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_LIBRARY'),
     'Library reading room',
     'Brown leather wallet with a bus pass',
     'Brown leather wallet containing a bus pass and a small library receipt. Returned after a completed handover.',
     DATE_SUB(NOW(6), INTERVAL 41 DAY), 'PUBLISHED', DATE_ADD(NOW(6), INTERVAL 49 DAY),
     DATE_SUB(NOW(6), INTERVAL 40 DAY), DATE_SUB(NOW(6), INTERVAL 40 DAY)),
    (8022, 'LOST', 9005, (SELECT category_id FROM categories WHERE category_code = 'DOCUMENTS'),
     (SELECT location_id FROM campus_locations WHERE location_code = 'DEMO_LIBRARY'),
     'Library reading room',
     'Brown leather wallet with a bus pass',
     'Brown leather wallet with a bus pass and a library receipt. Recovered after collection at the Main Library.',
     DATE_SUB(NOW(6), INTERVAL 42 DAY), 'PUBLISHED', DATE_ADD(NOW(6), INTERVAL 48 DAY),
     DATE_SUB(NOW(6), INTERVAL 41 DAY), DATE_SUB(NOW(6), INTERVAL 41 DAY));

INSERT INTO lost_report_details (report_id, recovery_status, private_identifiers) VALUES
    (8001, 'OPEN', 'Green notebook and a blue laptop sticker.'),
    (8003, 'RECOVERED', 'Campus card and a blue sticker on the back.'),
    (8005, 'OPEN', 'Lock-screen photo of a mountain.'),
    (8008, 'OPEN', 'Tag number starts with 4.'),
    (8009, 'OPEN', 'Name written inside the front cover.'),
    (8011, 'OPEN', 'Faculty logo stitched on the chest.'),
    (8015, 'OPEN', 'Bank card in the middle slot.'),
    (8017, 'RECOVERED', 'Thesis folder named draft-final.'),
    (8022, 'RECOVERED', 'Library receipt dated last month.');

INSERT INTO found_report_details (report_id, found_item_status, private_identifiers, is_valuable) VALUES
    (8002, 'AVAILABLE', 'Green notebook and a blue laptop sticker.', FALSE),
    (8004, 'RETURNED', 'Campus card and a blue sticker on the back.', FALSE),
    (8006, 'RESERVED_FOR_COLLECTION', 'Wooden handle, no name tag.', FALSE),
    (8007, 'AVAILABLE', 'Handwritten letter on the case label.', FALSE),
    (8010, 'AWAITING_STORAGE', 'Charging case has a small scratch.', TRUE),
    (8012, 'AVAILABLE', 'Travel stickers include a mountain.', FALSE),
    (8014, 'AVAILABLE', 'ID slot contains a campus card.', TRUE),
    (8016, 'RETURNED', 'Blue sticker with initials.', FALSE),
    (8018, 'AVAILABLE', 'Small ink mark on the left cuff.', FALSE),
    (8020, 'AVAILABLE', 'Initials scratched on the back.', TRUE),
    (8021, 'RETURNED', 'Library receipt inside the note compartment.', FALSE);

-- ---------------------------------------------------------------------------
-- Status, recovery, custody, and item-state history for analytics screens.
-- ---------------------------------------------------------------------------
INSERT INTO report_status_history (report_id, from_status, to_status, changed_by, reason, changed_at)
SELECT report_id, NULL, 'SUBMITTED', reporter_id, 'Report submitted.', created_at
FROM item_reports
WHERE report_id BETWEEN 8001 AND 8099;

INSERT INTO report_status_history (report_id, from_status, to_status, changed_by, reason, changed_at)
SELECT report_id, 'SUBMITTED', 'IN_REVIEW', 9002, 'Moderation review started.',
       DATE_ADD(created_at, INTERVAL 3 HOUR)
FROM item_reports
WHERE report_id BETWEEN 8001 AND 8099
  AND publication_status IN ('PUBLISHED', 'REJECTED');

INSERT INTO report_status_history (report_id, from_status, to_status, changed_by, reason, changed_at)
SELECT report_id, 'IN_REVIEW', 'PUBLISHED', 9001, 'Report checked and published.',
       DATE_ADD(created_at, INTERVAL 1 DAY)
FROM item_reports
WHERE report_id BETWEEN 8001 AND 8099
  AND publication_status = 'PUBLISHED';

INSERT INTO report_status_history (report_id, from_status, to_status, changed_by, reason, changed_at)
VALUES (8011, 'IN_REVIEW', 'REJECTED', 9001,
        'Public description needs a clearer item identifier.',
        DATE_SUB(NOW(6), INTERVAL 8 DAY));

INSERT INTO lost_recovery_history
    (lost_report_id, from_status, to_status, changed_by, reason, changed_at)
VALUES
    (8003, 'OPEN', 'RECOVERED', 9002, 'Recovered after a completed handover.',
     DATE_SUB(NOW(6), INTERVAL 31 DAY)),
    (8017, 'OPEN', 'RECOVERED', 9002, 'Recovered after a completed handover.',
     DATE_SUB(NOW(6), INTERVAL 8 DAY)),
    (8022, 'OPEN', 'RECOVERED', 9002, 'Recovered after a completed handover.',
     DATE_SUB(NOW(6), INTERVAL 30 DAY));

INSERT INTO item_state_history
    (found_report_id, from_state, to_state, changed_by, reason, changed_at)
SELECT f.report_id, NULL, 'AWAITING_STORAGE', r.reporter_id,
       'Found report submitted.', r.created_at
FROM found_report_details f
JOIN item_reports r ON r.report_id = f.report_id
WHERE f.report_id BETWEEN 8001 AND 8099;

INSERT INTO item_state_history
    (found_report_id, from_state, to_state, changed_by, reason, changed_at)
SELECT f.report_id, 'AWAITING_STORAGE', 'AVAILABLE', 9002, 'Item checked in and stored.',
       DATE_ADD(r.created_at, INTERVAL 4 HOUR)
FROM found_report_details f
JOIN item_reports r ON r.report_id = f.report_id
WHERE f.report_id BETWEEN 8001 AND 8099
  AND f.report_id IN (8002, 8004, 8006, 8007, 8012, 8014, 8016, 8018, 8020, 8021);

INSERT INTO item_state_history
    (found_report_id, from_state, to_state, changed_by, reason, changed_at)
VALUES
    (8004, 'AVAILABLE', 'RESERVED_FOR_COLLECTION', 9002, 'Claim approved.',
     DATE_SUB(NOW(6), INTERVAL 32 DAY)),
    (8004, 'RESERVED_FOR_COLLECTION', 'RETURNED', 9002, 'Handover completed.',
     DATE_SUB(NOW(6), INTERVAL 31 DAY)),
    (8006, 'AVAILABLE', 'RESERVED_FOR_COLLECTION', 9002, 'Claim approved.',
     DATE_SUB(NOW(6), INTERVAL 2 DAY)),
    (8016, 'AVAILABLE', 'RESERVED_FOR_COLLECTION', 9002, 'Claim approved.',
     DATE_SUB(NOW(6), INTERVAL 9 DAY)),
    (8016, 'RESERVED_FOR_COLLECTION', 'RETURNED', 9002, 'Handover completed.',
     DATE_SUB(NOW(6), INTERVAL 8 DAY)),
    (8021, 'AVAILABLE', 'RESERVED_FOR_COLLECTION', 9002, 'Claim approved.',
     DATE_SUB(NOW(6), INTERVAL 31 DAY)),
    (8021, 'RESERVED_FOR_COLLECTION', 'RETURNED', 9002, 'Handover completed.',
     DATE_SUB(NOW(6), INTERVAL 30 DAY));

INSERT INTO custody_events
    (found_report_id, arrangement_id, storage_location_id, custodian_user_id,
     recorded_by, event_type, notes, occurred_at, recorded_at)
VALUES
    (8002, (SELECT arrangement_id FROM storage_arrangements WHERE arrangement_code = 'FINDER_HELD'),
     NULL, 9005, 9005, 'REPORTED', 'Finder keeps the item temporarily.',
     DATE_SUB(NOW(6), INTERVAL 44 DAY), DATE_SUB(NOW(6), INTERVAL 44 DAY)),
    (8004, (SELECT arrangement_id FROM storage_arrangements WHERE arrangement_code = 'FINDER_HELD'),
     NULL, 9003, 9003, 'REPORTED', 'Finder kept the item initially.',
     DATE_SUB(NOW(6), INTERVAL 35 DAY), DATE_SUB(NOW(6), INTERVAL 35 DAY)),
    (8004, (SELECT arrangement_id FROM storage_arrangements WHERE arrangement_code = 'DESIGNATED_OFFICE'),
     (SELECT storage_location_id FROM storage_locations WHERE location_code = 'DEMO_STORAGE_LIBRARY'),
     9002, 9002, 'DEPOSITED', 'Deposited at the Main Library storage cabinet.',
     DATE_SUB(NOW(6), INTERVAL 34 DAY), DATE_SUB(NOW(6), INTERVAL 34 DAY)),
    (8006, (SELECT arrangement_id FROM storage_arrangements WHERE arrangement_code = 'DESIGNATED_OFFICE'),
     (SELECT storage_location_id FROM storage_locations WHERE location_code = 'DEMO_STORAGE_PROPERTY'),
     9002, 9002, 'DEPOSITED', 'Deposited at the Campus Property Desk storage room.',
     DATE_SUB(NOW(6), INTERVAL 8 DAY), DATE_SUB(NOW(6), INTERVAL 8 DAY)),
    (8007, (SELECT arrangement_id FROM storage_arrangements WHERE arrangement_code = 'FINDER_HELD'),
     NULL, 9003, 9003, 'REPORTED', 'Finder keeps the glasses temporarily.',
     DATE_SUB(NOW(6), INTERVAL 14 DAY), DATE_SUB(NOW(6), INTERVAL 14 DAY)),
    (8010, (SELECT arrangement_id FROM storage_arrangements WHERE arrangement_code = 'FINDER_HELD'),
     NULL, 9005, 9005, 'REPORTED', 'Finder keeps the earbuds temporarily.',
     DATE_SUB(NOW(6), INTERVAL 6 HOUR), DATE_SUB(NOW(6), INTERVAL 6 HOUR)),
    (8012, (SELECT arrangement_id FROM storage_arrangements WHERE arrangement_code = 'FINDER_HELD'),
     NULL, 9004, 9004, 'REPORTED', 'Finder keeps the bottle temporarily.',
     DATE_SUB(NOW(6), INTERVAL 3 DAY), DATE_SUB(NOW(6), INTERVAL 3 DAY)),
    (8014, (SELECT arrangement_id FROM storage_arrangements WHERE arrangement_code = 'DESIGNATED_OFFICE'),
     (SELECT storage_location_id FROM storage_locations WHERE location_code = 'DEMO_STORAGE_PROPERTY'),
     9002, 9002, 'DEPOSITED', 'Deposited at the Campus Property Desk storage room as a valuable item.',
     DATE_SUB(NOW(6), INTERVAL 4 DAY), DATE_SUB(NOW(6), INTERVAL 4 DAY)),
    (8016, (SELECT arrangement_id FROM storage_arrangements WHERE arrangement_code = 'DESIGNATED_OFFICE'),
     (SELECT storage_location_id FROM storage_locations WHERE location_code = 'DEMO_STORAGE_PROPERTY'),
     9002, 9002, 'DEPOSITED', 'Deposited at the Campus Property Desk storage room.',
     DATE_SUB(NOW(6), INTERVAL 17 DAY), DATE_SUB(NOW(6), INTERVAL 17 DAY)),
    (8018, (SELECT arrangement_id FROM storage_arrangements WHERE arrangement_code = 'FINDER_HELD'),
     NULL, 9003, 9003, 'REPORTED', 'Finder keeps the jacket temporarily.',
     DATE_SUB(NOW(6), INTERVAL 11 DAY), DATE_SUB(NOW(6), INTERVAL 11 DAY)),
    (8020, (SELECT arrangement_id FROM storage_arrangements WHERE arrangement_code = 'DESIGNATED_OFFICE'),
     (SELECT storage_location_id FROM storage_locations WHERE location_code = 'DEMO_STORAGE_PROPERTY'),
     9002, 9002, 'DEPOSITED', 'Deposited at the Campus Property Desk storage room as a valuable item.',
     DATE_SUB(NOW(6), INTERVAL 2 DAY), DATE_SUB(NOW(6), INTERVAL 2 DAY)),
    (8021, (SELECT arrangement_id FROM storage_arrangements WHERE arrangement_code = 'DESIGNATED_OFFICE'),
     (SELECT storage_location_id FROM storage_locations WHERE location_code = 'DEMO_STORAGE_LIBRARY'),
     9002, 9002, 'DEPOSITED', 'Deposited at the Main Library storage cabinet.',
     DATE_SUB(NOW(6), INTERVAL 40 DAY), DATE_SUB(NOW(6), INTERVAL 40 DAY));

-- ---------------------------------------------------------------------------
-- Match suggestions, reviews, claims, claimant replies, and handovers.
-- ---------------------------------------------------------------------------
-- Demo reports have no uploaded photo files. Their display images are system
-- category placeholders (origin DEFAULT), so every IMAGE factor is zero with
-- IMAGE_NOT_PROVIDED and the non-image factors are rescaled over the 70-point
-- text/context budget, matching what the rules-v3 scorer produces.
INSERT INTO match_suggestions (
    suggestion_id, lost_report_id, found_report_id, algorithm_version,
    source_fingerprint, score_snapshot, current_snapshot, review_status,
    reviewed_by, reviewed_at, created_at
) VALUES
    (7001, 8001, 8002, 'rules-v3', SHA2('demo:8001:8002:rules-v3', 256), 84.23, TRUE,
     'CONFIRMED', 9001, DATE_SUB(NOW(6), INTERVAL 43 DAY), DATE_SUB(NOW(6), INTERVAL 43 DAY)),
    (7002, 8015, 8014, 'rules-v3', SHA2('demo:8015:8014:rules-v3', 256), 89.94, TRUE,
     'PENDING', NULL, NULL, DATE_SUB(NOW(6), INTERVAL 4 DAY)),
    (7003, 8003, 8004, 'rules-v3', SHA2('demo:8003:8004:rules-v3', 256), 90.00, FALSE,
     'CONFIRMED', 9001, DATE_SUB(NOW(6), INTERVAL 34 DAY), DATE_SUB(NOW(6), INTERVAL 34 DAY)),
    (7004, 8017, 8016, 'rules-v3', SHA2('demo:8017:8016:rules-v3', 256), 92.85, FALSE,
     'CONFIRMED', 9001, DATE_SUB(NOW(6), INTERVAL 9 DAY), DATE_SUB(NOW(6), INTERVAL 9 DAY)),
    (7005, 8022, 8021, 'rules-v3', SHA2('demo:8022:8021:rules-v3', 256), 90.00, FALSE,
     'CONFIRMED', 9001, DATE_SUB(NOW(6), INTERVAL 31 DAY), DATE_SUB(NOW(6), INTERVAL 31 DAY)),
    (7006, 8008, 8007, 'rules-v3', SHA2('demo:8008:8007:rules-v3', 256), 16.44, FALSE,
     'DISMISSED', 9001, DATE_SUB(NOW(6), INTERVAL 10 DAY), DATE_SUB(NOW(6), INTERVAL 10 DAY));

INSERT INTO match_factors (suggestion_id, factor_code, contribution_points, explanation_code) VALUES
    (7001, 'IMAGE', 0.00, 'IMAGE_NOT_PROVIDED'),
    (7001, 'CATEGORY', 21.43, 'CATEGORY_SAME'),
    (7001, 'NAME', 21.43, 'NAME_CLOSE'),
    (7001, 'DESCRIPTION', 12.80, 'DESCRIPTION_SHARED_TERMS'),
    (7001, 'CHARACTERISTICS', 14.29, 'CHARACTERISTICS_MATCH'),
    (7001, 'DATE', 7.14, 'DATE_WITHIN_24_HOURS'),
    (7001, 'LOCATION', 7.14, 'LOCATION_SAME'),
    (7002, 'IMAGE', 0.00, 'IMAGE_NOT_PROVIDED'),
    (7002, 'CATEGORY', 21.43, 'CATEGORY_SAME'),
    (7002, 'NAME', 18.57, 'NAME_CLOSE'),
    (7002, 'DESCRIPTION', 17.09, 'DESCRIPTION_SHARED_TERMS'),
    (7002, 'CHARACTERISTICS', 18.57, 'CHARACTERISTICS_MATCH'),
    (7002, 'DATE', 7.14, 'DATE_WITHIN_24_HOURS'),
    (7002, 'LOCATION', 7.14, 'LOCATION_SAME'),
    (7003, 'IMAGE', 0.00, 'IMAGE_NOT_PROVIDED'),
    (7003, 'CATEGORY', 21.43, 'CATEGORY_SAME'),
    (7003, 'NAME', 21.43, 'NAME_CLOSE'),
    (7003, 'DESCRIPTION', 14.29, 'DESCRIPTION_SHARED_TERMS'),
    (7003, 'CHARACTERISTICS', 18.57, 'CHARACTERISTICS_MATCH'),
    (7003, 'DATE', 7.14, 'DATE_WITHIN_24_HOURS'),
    (7003, 'LOCATION', 7.14, 'LOCATION_SAME'),
    (7004, 'IMAGE', 0.00, 'IMAGE_NOT_PROVIDED'),
    (7004, 'CATEGORY', 21.43, 'CATEGORY_SAME'),
    (7004, 'NAME', 21.43, 'NAME_CLOSE'),
    (7004, 'DESCRIPTION', 17.14, 'DESCRIPTION_SHARED_TERMS'),
    (7004, 'CHARACTERISTICS', 18.57, 'CHARACTERISTICS_MATCH'),
    (7004, 'DATE', 7.14, 'DATE_WITHIN_24_HOURS'),
    (7004, 'LOCATION', 7.14, 'LOCATION_SAME'),
    (7005, 'IMAGE', 0.00, 'IMAGE_NOT_PROVIDED'),
    (7005, 'CATEGORY', 21.43, 'CATEGORY_SAME'),
    (7005, 'NAME', 21.43, 'NAME_CLOSE'),
    (7005, 'DESCRIPTION', 14.29, 'DESCRIPTION_SHARED_TERMS'),
    (7005, 'CHARACTERISTICS', 18.57, 'CHARACTERISTICS_MATCH'),
    (7005, 'DATE', 7.14, 'DATE_WITHIN_24_HOURS'),
    (7005, 'LOCATION', 7.14, 'LOCATION_SAME'),
    (7006, 'IMAGE', 0.00, 'IMAGE_NOT_PROVIDED'),
    (7006, 'CATEGORY', 0.00, 'CATEGORY_DIFFERENT'),
    (7006, 'NAME', 0.00, 'NAME_NO_OVERLAP'),
    (7006, 'DESCRIPTION', 6.79, 'DESCRIPTION_SOME_OVERLAP'),
    (7006, 'CHARACTERISTICS', 4.29, 'CHARACTERISTICS_SOME_OVERLAP'),
    (7006, 'DATE', 5.36, 'DATE_WITHIN_3_DAYS'),
    (7006, 'LOCATION', 0.00, 'LOCATION_NO_OVERLAP');

INSERT INTO match_review_history
    (suggestion_id, from_status, to_status, changed_by, reason, changed_at)
VALUES
    (7001, 'PENDING', 'CONFIRMED', 9001, 'Public facts are consistent; owner contacted.',
     DATE_SUB(NOW(6), INTERVAL 43 DAY)),
    (7003, 'PENDING', 'CONFIRMED', 9001, 'Public facts are consistent; owner contacted.',
     DATE_SUB(NOW(6), INTERVAL 34 DAY)),
    (7004, 'PENDING', 'CONFIRMED', 9001, 'Public facts are consistent; owner contacted.',
     DATE_SUB(NOW(6), INTERVAL 9 DAY)),
    (7005, 'PENDING', 'CONFIRMED', 9001, 'Public facts are consistent; owner contacted.',
     DATE_SUB(NOW(6), INTERVAL 31 DAY)),
    (7006, 'PENDING', 'DISMISSED', 9001, 'The public descriptions do not identify the same item.',
     DATE_SUB(NOW(6), INTERVAL 10 DAY));

INSERT INTO claims (claim_id, found_report_id, claimant_id, status, private_submission, created_at, updated_at) VALUES
    (6001, 8002, 9004, 'PENDING',
     'The backpack contains a green notebook and a laptop with a blue sticker. I can describe the tear on the side pocket.',
     DATE_SUB(NOW(6), INTERVAL 4 DAY), DATE_SUB(NOW(6), INTERVAL 4 DAY)),
    (6002, 8004, 9004, 'APPROVED',
     'The card holder contains a campus card and a transport card, both with a blue sticker on the back.',
     DATE_SUB(NOW(6), INTERVAL 33 DAY), DATE_SUB(NOW(6), INTERVAL 31 DAY)),
    (6003, 8006, 9005, 'APPROVED',
     'The umbrella has a wooden handle and a small repair mark near the tip.',
     DATE_SUB(NOW(6), INTERVAL 4 DAY), DATE_SUB(NOW(6), INTERVAL 2 DAY)),
    (6004, 8014, 9004, 'REJECTED',
     'I think this is my wallet. I cannot describe the contents yet.',
     DATE_SUB(NOW(6), INTERVAL 4 DAY), DATE_SUB(NOW(6), INTERVAL 3 DAY)),
    (6005, 8016, 9005, 'APPROVED',
     'The USB drive has a blue sticker and contains a folder named draft-final.',
     DATE_SUB(NOW(6), INTERVAL 12 DAY), DATE_SUB(NOW(6), INTERVAL 9 DAY)),
    (6006, 8021, 9005, 'APPROVED',
     'The wallet contains a bus pass and a library receipt dated last month.',
     DATE_SUB(NOW(6), INTERVAL 33 DAY), DATE_SUB(NOW(6), INTERVAL 31 DAY));

INSERT INTO claim_declarations (
    claim_id, claimant_id, declaration_version, declaration_text, typed_signature, accepted_at
) VALUES
    (6001, 9004, '2026-12-v1',
     'I declare that the item described in this found-item report belongs to me, and that the information I have provided in this claim is true and accurate to the best of my knowledge.

I understand that I am responsible for the accuracy of the ownership details and evidence I submit. Providing false or misleading information may lead to the claim being rejected and may be referred under the university''s student or staff conduct procedures.

I acknowledge that the university will review this claim and that a match suggestion or claim approval does not transfer ownership of the item.

If this claim is approved, I agree to collect the item in person at the arranged handover, to present valid identification when asked, and to follow the collection and safekeeping instructions given by university staff.

I understand that this claim, the details I provided, my typed signature below, and the eventual handover (if any) will be recorded and retained by the university for the administration of the lost and found service.',
     'Demo Student', DATE_SUB(NOW(6), INTERVAL 4 DAY)),
    (6002, 9004, '2026-12-v1',
     'I declare that the item described in this found-item report belongs to me, and that the information I have provided in this claim is true and accurate to the best of my knowledge.

I understand that I am responsible for the accuracy of the ownership details and evidence I submit. Providing false or misleading information may lead to the claim being rejected and may be referred under the university''s student or staff conduct procedures.

I acknowledge that the university will review this claim and that a match suggestion or claim approval does not transfer ownership of the item.

If this claim is approved, I agree to collect the item in person at the arranged handover, to present valid identification when asked, and to follow the collection and safekeeping instructions given by university staff.

I understand that this claim, the details I provided, my typed signature below, and the eventual handover (if any) will be recorded and retained by the university for the administration of the lost and found service.',
     'Demo Student', DATE_SUB(NOW(6), INTERVAL 33 DAY)),
    (6003, 9005, '2026-12-v1',
     'I declare that the item described in this found-item report belongs to me, and that the information I have provided in this claim is true and accurate to the best of my knowledge.

I understand that I am responsible for the accuracy of the ownership details and evidence I submit. Providing false or misleading information may lead to the claim being rejected and may be referred under the university''s student or staff conduct procedures.

I acknowledge that the university will review this claim and that a match suggestion or claim approval does not transfer ownership of the item.

If this claim is approved, I agree to collect the item in person at the arranged handover, to present valid identification when asked, and to follow the collection and safekeeping instructions given by university staff.

I understand that this claim, the details I provided, my typed signature below, and the eventual handover (if any) will be recorded and retained by the university for the administration of the lost and found service.',
     'Demo Student Two', DATE_SUB(NOW(6), INTERVAL 4 DAY)),
    (6004, 9004, '2026-12-v1',
     'I declare that the item described in this found-item report belongs to me, and that the information I have provided in this claim is true and accurate to the best of my knowledge.

I understand that I am responsible for the accuracy of the ownership details and evidence I submit. Providing false or misleading information may lead to the claim being rejected and may be referred under the university''s student or staff conduct procedures.

I acknowledge that the university will review this claim and that a match suggestion or claim approval does not transfer ownership of the item.

If this claim is approved, I agree to collect the item in person at the arranged handover, to present valid identification when asked, and to follow the collection and safekeeping instructions given by university staff.

I understand that this claim, the details I provided, my typed signature below, and the eventual handover (if any) will be recorded and retained by the university for the administration of the lost and found service.',
     'Demo Student', DATE_SUB(NOW(6), INTERVAL 4 DAY)),
    (6005, 9005, '2026-12-v1',
     'I declare that the item described in this found-item report belongs to me, and that the information I have provided in this claim is true and accurate to the best of my knowledge.

I understand that I am responsible for the accuracy of the ownership details and evidence I submit. Providing false or misleading information may lead to the claim being rejected and may be referred under the university''s student or staff conduct procedures.

I acknowledge that the university will review this claim and that a match suggestion or claim approval does not transfer ownership of the item.

If this claim is approved, I agree to collect the item in person at the arranged handover, to present valid identification when asked, and to follow the collection and safekeeping instructions given by university staff.

I understand that this claim, the details I provided, my typed signature below, and the eventual handover (if any) will be recorded and retained by the university for the administration of the lost and found service.',
     'Demo Student Two', DATE_SUB(NOW(6), INTERVAL 12 DAY)),
    (6006, 9005, '2026-12-v1',
     'I declare that the item described in this found-item report belongs to me, and that the information I have provided in this claim is true and accurate to the best of my knowledge.

I understand that I am responsible for the accuracy of the ownership details and evidence I submit. Providing false or misleading information may lead to the claim being rejected and may be referred under the university''s student or staff conduct procedures.

I acknowledge that the university will review this claim and that a match suggestion or claim approval does not transfer ownership of the item.

If this claim is approved, I agree to collect the item in person at the arranged handover, to present valid identification when asked, and to follow the collection and safekeeping instructions given by university staff.

I understand that this claim, the details I provided, my typed signature below, and the eventual handover (if any) will be recorded and retained by the university for the administration of the lost and found service.',
     'Demo Student Two', DATE_SUB(NOW(6), INTERVAL 33 DAY));

INSERT INTO claim_status_history
    (claim_id, from_status, to_status, changed_by, decision_reason, changed_at)
VALUES
    (6001, NULL, 'PENDING', 9004, 'Claim submitted.', DATE_SUB(NOW(6), INTERVAL 4 DAY)),
    (6002, NULL, 'PENDING', 9004, 'Claim submitted.', DATE_SUB(NOW(6), INTERVAL 33 DAY)),
    (6002, 'PENDING', 'UNDER_REVIEW', 9002, 'Evidence review started.', DATE_SUB(NOW(6), INTERVAL 32 DAY)),
    (6002, 'UNDER_REVIEW', 'APPROVED', 9002, 'Private details match the finder description.', DATE_SUB(NOW(6), INTERVAL 31 DAY)),
    (6003, NULL, 'PENDING', 9005, 'Claim submitted.', DATE_SUB(NOW(6), INTERVAL 4 DAY)),
    (6003, 'PENDING', 'UNDER_REVIEW', 9002, 'Evidence review started.', DATE_SUB(NOW(6), INTERVAL 3 DAY)),
    (6003, 'UNDER_REVIEW', 'APPROVED', 9002, 'Private details match the finder description.', DATE_SUB(NOW(6), INTERVAL 2 DAY)),
    (6004, NULL, 'PENDING', 9004, 'Claim submitted.', DATE_SUB(NOW(6), INTERVAL 4 DAY)),
    (6004, 'PENDING', 'UNDER_REVIEW', 9002, 'Evidence review started.', DATE_SUB(NOW(6), INTERVAL 4 DAY)),
    (6004, 'UNDER_REVIEW', 'REJECTED', 9002, 'The private submission does not identify the wallet contents.', DATE_SUB(NOW(6), INTERVAL 3 DAY)),
    (6005, NULL, 'PENDING', 9005, 'Claim submitted.', DATE_SUB(NOW(6), INTERVAL 12 DAY)),
    (6005, 'PENDING', 'APPROVED', 9002, 'Private details match the finder description.', DATE_SUB(NOW(6), INTERVAL 9 DAY)),
    (6006, NULL, 'PENDING', 9005, 'Claim submitted.', DATE_SUB(NOW(6), INTERVAL 33 DAY)),
    (6006, 'PENDING', 'APPROVED', 9002, 'Private details match the finder description.', DATE_SUB(NOW(6), INTERVAL 31 DAY));

INSERT INTO claimant_responses (claim_id, claimant_id, response_text, created_at)
VALUES (6004, 9004,
        'I can provide the card issuer name and the wallet lining color if needed.',
        DATE_SUB(NOW(6), INTERVAL 3 DAY));

INSERT INTO handover_records (
    handover_id, found_report_id, claim_id, recorded_by, outcome,
    scheduled_at, completed_at, collection_instructions, completion_notes, created_at
) VALUES
    (5001, 8004, 6002, 9002, 'COMPLETED',
     DATE_SUB(NOW(6), INTERVAL 32 DAY), DATE_SUB(NOW(6), INTERVAL 31 DAY),
     'Collect from the Campus Property Desk with photo identification.',
     'Handover completed after affiliation verification.',
     DATE_SUB(NOW(6), INTERVAL 32 DAY)),
    (5002, 8006, 6003, 9002, 'SCHEDULED',
     DATE_ADD(NOW(6), INTERVAL 2 DAY), NULL,
     'Collect from the Campus Property Desk with photo identification.',
     NULL, DATE_SUB(NOW(6), INTERVAL 2 DAY)),
    (5003, 8016, 6005, 9002, 'COMPLETED',
     DATE_SUB(NOW(6), INTERVAL 9 DAY), DATE_SUB(NOW(6), INTERVAL 8 DAY),
     'Collect from the Campus Property Desk with photo identification.',
     'Handover completed after the claimant described the file folder.',
     DATE_SUB(NOW(6), INTERVAL 9 DAY)),
    (5004, 8021, 6006, 9002, 'COMPLETED',
     DATE_SUB(NOW(6), INTERVAL 31 DAY), DATE_SUB(NOW(6), INTERVAL 30 DAY),
     'Collect from the Main Library storage cabinet with photo identification.',
     'Handover completed after the claimant described the wallet contents.',
     DATE_SUB(NOW(6), INTERVAL 31 DAY));

INSERT INTO handover_status_history
    (handover_id, from_outcome, to_outcome, changed_by, reason, changed_at)
VALUES
    (5001, NULL, 'SCHEDULED', 9002, 'Handover scheduled.', DATE_SUB(NOW(6), INTERVAL 32 DAY)),
    (5001, 'SCHEDULED', 'COMPLETED', 9002, 'Handover completed.', DATE_SUB(NOW(6), INTERVAL 31 DAY)),
    (5002, NULL, 'SCHEDULED', 9002, 'Handover scheduled.', DATE_SUB(NOW(6), INTERVAL 2 DAY)),
    (5003, NULL, 'SCHEDULED', 9002, 'Handover scheduled.', DATE_SUB(NOW(6), INTERVAL 9 DAY)),
    (5003, 'SCHEDULED', 'COMPLETED', 9002, 'Handover completed.', DATE_SUB(NOW(6), INTERVAL 8 DAY)),
    (5004, NULL, 'SCHEDULED', 9002, 'Handover scheduled.', DATE_SUB(NOW(6), INTERVAL 31 DAY)),
    (5004, 'SCHEDULED', 'COMPLETED', 9002, 'Handover completed.', DATE_SUB(NOW(6), INTERVAL 30 DAY));

-- ---------------------------------------------------------------------------
-- Inbox, audit, and administrative activity examples.
-- ---------------------------------------------------------------------------
INSERT INTO notifications (
    notification_id, recipient_id, event_type, title, body,
    report_id, claim_id, suggestion_id, dedupe_key, read_at, created_at
) VALUES
    (3001, 9004, 'MATCH_SUGGESTED', 'Possible match found',
     'Your report "Blue backpack with a laptop sleeve" has a possible match. Take a look and check whether it is yours. A match is only a suggestion, not proof of ownership.',
     NULL, NULL, 7001, 'match-suggested:7001', NULL, DATE_SUB(NOW(6), INTERVAL 43 DAY)),
    (3002, 9005, 'MATCH_SUGGESTED', 'Possible match found',
     'Your report "Blue backpack with a laptop sleeve" has a possible match. Take a look and check whether it is yours. A match is only a suggestion, not proof of ownership.',
     NULL, NULL, 7001, 'match-suggested:7001', NULL, DATE_SUB(NOW(6), INTERVAL 43 DAY)),
    (3003, 9004, 'MATCH_CONFIRMED', 'Possible match confirmed',
     'An admin confirmed a possible match for your report "Blue backpack with a laptop sleeve". Open the possible match to see the details.',
     NULL, NULL, 7001, 'match-confirmed:7001', DATE_SUB(NOW(6), INTERVAL 42 DAY), DATE_SUB(NOW(6), INTERVAL 43 DAY)),
    (3004, 9004, 'CLAIM_STATUS_CHANGED', 'Claim approved',
     'Your claim for "Student card holder with campus card" was approved. Reason: Private details match the finder description.',
     NULL, 6002, NULL, 'seed:3004', DATE_SUB(NOW(6), INTERVAL 31 DAY), DATE_SUB(NOW(6), INTERVAL 31 DAY)),
    (3005, 9004, 'CLAIM_STATUS_CHANGED', 'Claim rejected',
     'Your claim for "Black leather wallet with an ID slot" was rejected. Reason: The private submission does not identify the wallet contents.',
     NULL, 6004, NULL, 'seed:3005', NULL, DATE_SUB(NOW(6), INTERVAL 3 DAY)),
    (3006, 9005, 'CLAIM_STATUS_CHANGED', 'Claim approved',
     'Your claim for "Black folding umbrella" was approved. Reason: Private details match the finder description.',
     NULL, 6003, NULL, 'seed:3006', NULL, DATE_SUB(NOW(6), INTERVAL 2 DAY)),
    (3007, 9005, 'MATCH_CONFIRMED', 'Possible match confirmed',
     'An admin confirmed a possible match for your report "Blue backpack with a laptop sleeve". Open the possible match to see the details.',
     NULL, NULL, 7001, 'match-confirmed:7001', DATE_SUB(NOW(6), INTERVAL 42 DAY), DATE_SUB(NOW(6), INTERVAL 43 DAY)),
    (3008, 9003, 'REPORT_MODERATED', 'Report rejected',
     'Your report "Grey hoodie with a faculty logo" was rejected. Reason: Public description needs a clearer item identifier.',
     8011, NULL, NULL, 'seed:3008', DATE_SUB(NOW(6), INTERVAL 8 DAY), DATE_SUB(NOW(6), INTERVAL 8 DAY)),
    (3009, 9001, 'CLAIM_SUBMITTED_REVIEW', 'New claim needs review',
     'Someone submitted a private claim for "Blue backpack with a laptop sleeve".',
     NULL, 6001, NULL, 'claim-review:6001', NULL, DATE_SUB(NOW(6), INTERVAL 4 DAY)),
    (3010, 9005, 'REPORT_MODERATED', 'Report published',
     'Your report "Calculus textbook with handwritten notes" is now published.',
     8009, NULL, NULL, 'seed:3010', NULL, DATE_SUB(NOW(6), INTERVAL 1 DAY)),
    (3011, 9005, 'REPORT_SUBMITTED', 'Report awaiting moderation',
     'Your found report "Wireless earbuds in a charging case" was submitted for moderation.',
     8010, NULL, NULL, 'seed:3011', NULL, DATE_SUB(NOW(6), INTERVAL 6 HOUR));

INSERT INTO audit_logs (actor_id, action_code, resource_type, resource_id, event_summary, occurred_at) VALUES
    (9001, 'ACCOUNT_VERIFIED', 'USER', 9002, 'Staff affiliation verified.', DATE_SUB(NOW(6), INTERVAL 60 DAY)),
    (9001, 'STAFF_PRIVILEGE_GRANTED', 'USER', 9002, 'Staff privilege granted.', DATE_SUB(NOW(6), INTERVAL 59 DAY)),
    (9001, 'ACCOUNT_VERIFIED', 'USER', 9003, 'Teacher affiliation verified.', DATE_SUB(NOW(6), INTERVAL 60 DAY)),
    (9001, 'ACCOUNT_VERIFIED', 'USER', 9004, 'Student affiliation verified.', DATE_SUB(NOW(6), INTERVAL 60 DAY)),
    (9002, 'REPORT_PUBLISHED', 'REPORT', 8001, 'Report published after moderation.', DATE_SUB(NOW(6), INTERVAL 44 DAY)),
    (9002, 'REPORT_PUBLISHED', 'REPORT', 8002, 'Report published after moderation.', DATE_SUB(NOW(6), INTERVAL 43 DAY)),
    (9001, 'MATCH_CONFIRMED', 'MATCH', 7001, 'Possible match confirmed.', DATE_SUB(NOW(6), INTERVAL 43 DAY)),
    (9002, 'CLAIM_APPROVED', 'CLAIM', 6002, 'Claim approved.', DATE_SUB(NOW(6), INTERVAL 31 DAY)),
    (9002, 'HANDOVER_COMPLETED', 'HANDOVER', 5001, 'Handover completed.', DATE_SUB(NOW(6), INTERVAL 31 DAY)),
    (9001, 'REPORT_REJECTED', 'REPORT', 8011, 'Report rejected with feedback.', DATE_SUB(NOW(6), INTERVAL 8 DAY)),
    (9002, 'CLAIM_REJECTED', 'CLAIM', 6004, 'Claim rejected.', DATE_SUB(NOW(6), INTERVAL 3 DAY)),
    (9002, 'HANDOVER_SCHEDULED', 'HANDOVER', 5002, 'Handover scheduled.', DATE_SUB(NOW(6), INTERVAL 2 DAY));

-- The curated snapshots above already reflect the current matching version, so
-- startup reconciliation should not replace them on first boot.
UPDATE system_settings SET setting_value = 'rules-v3'
WHERE setting_key = 'matching.reconciled_version';
