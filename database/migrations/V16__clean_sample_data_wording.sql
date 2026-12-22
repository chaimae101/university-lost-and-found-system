-- Replace artificial sample-data wording with natural, professional text on
-- databases that already contain the opt-in sample rows. User-created rows are
-- outside the reserved sample identifier ranges and are left untouched.

UPDATE users
SET verification_note = CASE user_id
    WHEN 9001 THEN 'Campus Services staff account.'
    WHEN 9002 THEN 'Campus Property Desk staff account.'
    WHEN 9003 THEN 'School of Computer Science faculty account.'
    WHEN 9004 THEN 'Software Engineering student account.'
    WHEN 9005 THEN 'Student ID submitted; awaiting verification.'
    WHEN 9006 THEN 'Account suspended pending review.'
    ELSE verification_note
END
WHERE user_id BETWEEN 9001 AND 9099
  AND (verification_note LIKE '%demonstration%' OR verification_note LIKE '%not a real person%');

UPDATE campus_locations
SET display_name = TRIM(REPLACE(display_name, '(demonstration location)', '')),
    notes = CASE location_code
        WHEN 'DEMO_LIBRARY' THEN 'Main campus library.'
        WHEN 'DEMO_TEACHING_A' THEN 'Teaching building on the main campus.'
        WHEN 'DEMO_TEACHING_B' THEN 'Teaching building with computer labs.'
        WHEN 'DEMO_DORMITORY' THEN 'Student residence area.'
        WHEN 'DEMO_CANTEEN' THEN 'Campus dining hall.'
        WHEN 'DEMO_SPORTS' THEN 'Sports field and gym.'
        WHEN 'DEMO_MAIN_GATE' THEN 'Main entrance to the campus.'
        WHEN 'DEMO_ADMIN' THEN 'Administration offices.'
        WHEN 'DEMO_PROPERTY_DESK' THEN 'Campus property desk for lost and found items.'
        WHEN 'DEMO_SELF_SERVICE' THEN 'Unattended collection point.'
        ELSE notes
    END
WHERE location_code IN (
    'DEMO_LIBRARY', 'DEMO_TEACHING_A', 'DEMO_TEACHING_B', 'DEMO_DORMITORY',
    'DEMO_CANTEEN', 'DEMO_SPORTS', 'DEMO_MAIN_GATE', 'DEMO_ADMIN',
    'DEMO_PROPERTY_DESK', 'DEMO_SELF_SERVICE'
);

UPDATE storage_locations
SET display_name = TRIM(REPLACE(display_name, '(demonstration)', ''))
WHERE location_code IN (
    'DEMO_STORAGE_LIBRARY', 'DEMO_STORAGE_PROPERTY', 'DEMO_STORAGE_SELF_SERVICE'
);

UPDATE system_settings
SET setting_value = 'Contact the designated campus property desk or university staff before depositing valuable items, and confirm the current collection procedure with the university.'
WHERE setting_key = 'safekeeping.contact_instructions'
  AND setting_value LIKE '%demonstration%';

UPDATE item_reports
SET public_description = CASE report_id
    WHEN 8004 THEN 'Small brown card holder with a campus card and a public-transport card. Held at the Main Library storage cabinet.'
    WHEN 8006 THEN 'Plain black folding umbrella with a wooden handle. Deposited at the Campus Property Desk storage room.'
    WHEN 8010 THEN 'White wireless earbuds in a small charging case. Flagged as potentially valuable and awaiting moderation.'
    WHEN 8011 THEN 'Grey hoodie with a small faculty logo on the chest. Left in the changing area.'
    WHEN 8014 THEN 'Black leather wallet with a clear ID slot. Flagged as potentially valuable and held at the Campus Property Desk.'
    WHEN 8016 THEN 'Silver USB drive labelled with a small blue sticker. Deposited at the Campus Property Desk and returned after verification.'
    WHEN 8017 THEN 'Silver USB drive with a blue sticker. Contains draft thesis files. Recovered after collection at the Campus Property Desk.'
    WHEN 8020 THEN 'Black scientific calculator with a sliding cover. Flagged as potentially valuable and deposited at the Campus Property Desk.'
    WHEN 8022 THEN 'Brown leather wallet with a bus pass and a library receipt. Recovered after collection at the Main Library.'
    ELSE public_description
END
WHERE report_id BETWEEN 8001 AND 8099;

UPDATE lost_report_details
SET private_identifiers = CASE report_id
    WHEN 8001 THEN 'Green notebook and a blue laptop sticker.'
    WHEN 8003 THEN 'Campus card and a blue sticker on the back.'
    WHEN 8005 THEN 'Lock-screen photo of a mountain.'
    WHEN 8008 THEN 'Tag number starts with 4.'
    WHEN 8009 THEN 'Name written inside the front cover.'
    WHEN 8011 THEN 'Faculty logo stitched on the chest.'
    WHEN 8015 THEN 'Bank card in the middle slot.'
    WHEN 8017 THEN 'Thesis folder named draft-final.'
    WHEN 8022 THEN 'Library receipt dated last month.'
    ELSE private_identifiers
END
WHERE report_id BETWEEN 8001 AND 8099
  AND private_identifiers LIKE 'DEMO PRIVATE:%';

UPDATE found_report_details
SET private_identifiers = CASE report_id
    WHEN 8002 THEN 'Green notebook and a blue laptop sticker.'
    WHEN 8004 THEN 'Campus card and a blue sticker on the back.'
    WHEN 8006 THEN 'Wooden handle, no name tag.'
    WHEN 8007 THEN 'Handwritten letter on the case label.'
    WHEN 8010 THEN 'Charging case has a small scratch.'
    WHEN 8012 THEN 'Travel stickers include a mountain.'
    WHEN 8014 THEN 'ID slot contains a campus card.'
    WHEN 8016 THEN 'Blue sticker with initials.'
    WHEN 8018 THEN 'Small ink mark on the left cuff.'
    WHEN 8020 THEN 'Initials scratched on the back.'
    WHEN 8021 THEN 'Library receipt inside the note compartment.'
    ELSE private_identifiers
END
WHERE report_id BETWEEN 8001 AND 8099
  AND private_identifiers LIKE 'DEMO PRIVATE:%';

UPDATE report_status_history
SET reason = CASE reason
    WHEN 'Demonstration report submitted.' THEN 'Report submitted.'
    WHEN 'Demonstration moderation started.' THEN 'Moderation review started.'
    WHEN 'Demonstration moderation approved.' THEN 'Report checked and published.'
    WHEN 'Demonstration rejection: public description needs a clearer item identifier.'
        THEN 'Public description needs a clearer item identifier.'
    ELSE reason
END
WHERE report_id BETWEEN 8001 AND 8099;

UPDATE lost_recovery_history
SET reason = 'Recovered after a completed handover.'
WHERE lost_report_id BETWEEN 8001 AND 8099
  AND reason = 'Recovered through a completed demonstration handover.';

UPDATE item_state_history
SET reason = CASE reason
    WHEN 'Demonstration found report submitted.' THEN 'Found report submitted.'
    WHEN 'Demonstration item checked in.' THEN 'Item checked in and stored.'
    WHEN 'Demonstration claim approved.' THEN 'Claim approved.'
    WHEN 'Demonstration handover completed.' THEN 'Handover completed.'
    ELSE reason
END
WHERE found_report_id BETWEEN 8001 AND 8099;

UPDATE custody_events
SET notes = REPLACE(
    REPLACE(notes,
        'the demonstration library storage point',
        'the Main Library storage cabinet'),
    'the demonstration property desk',
    'the Campus Property Desk storage room')
WHERE found_report_id BETWEEN 8001 AND 8099
  AND notes LIKE '%demonstration%';

UPDATE claims
SET private_submission = REPLACE(private_submission, 'DEMO PRIVATE CLAIM: ', '')
WHERE claim_id BETWEEN 6001 AND 6099
  AND private_submission LIKE 'DEMO PRIVATE CLAIM:%';

UPDATE claimant_responses
SET response_text = REPLACE(response_text, 'DEMO PRIVATE RESPONSE: ', '')
WHERE claim_id BETWEEN 6001 AND 6099
  AND response_text LIKE 'DEMO PRIVATE RESPONSE:%';

UPDATE claim_status_history
SET decision_reason = CASE decision_reason
    WHEN 'Demonstration claim submitted.' THEN 'Claim submitted.'
    WHEN 'Demonstration evidence review started.' THEN 'Evidence review started.'
    ELSE decision_reason
END
WHERE claim_id BETWEEN 6001 AND 6099;

UPDATE handover_records
SET collection_instructions = REPLACE(
        REPLACE(collection_instructions,
            'the demonstration property desk',
            'the Campus Property Desk'),
        'the demonstration library storage point',
        'the Main Library storage cabinet'),
    completion_notes = REPLACE(completion_notes, 'Demonstration handover', 'Handover')
WHERE handover_id BETWEEN 5001 AND 5099;

UPDATE handover_status_history
SET reason = CASE reason
    WHEN 'Demonstration handover scheduled.' THEN 'Handover scheduled.'
    WHEN 'Demonstration handover completed.' THEN 'Handover completed.'
    ELSE reason
END
WHERE handover_id BETWEEN 5001 AND 5099;

UPDATE notifications
SET body = REPLACE(body, 'Demonstration rejection: ', '')
WHERE notification_id BETWEEN 3001 AND 3099
  AND body LIKE '%Demonstration rejection:%';

UPDATE audit_logs
SET event_summary = REPLACE(
    REPLACE(
        REPLACE(
            REPLACE(
                REPLACE(
                    REPLACE(
                        REPLACE(event_summary,
                            'Demonstration staff', 'Staff'),
                        'Demonstration teacher', 'Teacher'),
                    'Demonstration student', 'Student'),
                'Demonstration report', 'Report'),
            'Demonstration match', 'Possible match'),
        'Demonstration claim', 'Claim'),
    'Demonstration handover', 'Handover')
WHERE actor_id BETWEEN 9001 AND 9099
  AND event_summary LIKE 'Demonstration%';

-- Record the accepted declaration for the sample claims created with the
-- versioned declaration text, since those claims predate migration V14.
INSERT INTO claim_declarations (
    claim_id, claimant_id, declaration_version, declaration_text,
    typed_signature, accepted_at
)
SELECT c.claim_id,
       c.claimant_id,
       '2026-12-v1',
       'I declare that the item described in this found-item report belongs to me, and that the information I have provided in this claim is true and accurate to the best of my knowledge.

I understand that I am responsible for the accuracy of the ownership details and evidence I submit. Providing false or misleading information may lead to the claim being rejected and may be referred under the university''s student or staff conduct procedures.

I acknowledge that the university will review this claim and that a match suggestion or claim approval does not transfer ownership of the item.

If this claim is approved, I agree to collect the item in person at the arranged handover, to present valid identification when asked, and to follow the collection and safekeeping instructions given by university staff.

I understand that this claim, the details I provided, my typed signature below, and the eventual handover (if any) will be recorded and retained by the university for the administration of the lost and found service.',
       u.display_name,
       c.created_at
FROM claims c
JOIN users u ON u.user_id = c.claimant_id
WHERE c.claim_id BETWEEN 6001 AND 6099
  AND c.claimant_id IN (9004, 9005)
  AND c.found_report_id BETWEEN 8001 AND 8099
  AND NOT EXISTS (
      SELECT 1 FROM claim_declarations d WHERE d.claim_id = c.claim_id
  );
