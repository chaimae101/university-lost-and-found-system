"""Static contract checks for migration files and generated SQL snapshots.

These checks do not replace applying the migrations to a real MySQL server.
"""

import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent
MIGRATIONS = ROOT / "migrations"


def version_order(path: Path) -> int:
    return int(path.name.split("__", 1)[0][1:])


class MigrationContractTests(unittest.TestCase):
    def test_schema_snapshot_matches_all_ddl_migrations(self):
        sources = [
            path
            for path in sorted(MIGRATIONS.glob("V*__*.sql"), key=version_order)
            if not path.name.endswith("_reference_data.sql")
        ]
        source = "\n\n".join(path.read_text(encoding="utf-8").rstrip() for path in sources)
        snapshot = (ROOT / "schema.sql").read_text(encoding="utf-8")
        self.assertEqual(
            snapshot,
            "-- Generated schema snapshot from all DDL migrations; edit migrations, then regenerate.\n\n"
            + source
            + "\n",
        )

    def test_seed_snapshot_matches_v2_migration(self):
        source = (MIGRATIONS / "V2__reference_data.sql").read_text(encoding="utf-8").rstrip()
        snapshot = (ROOT / "seed.sql").read_text(encoding="utf-8")
        self.assertEqual(
            snapshot,
            "-- Generated snapshot from migrations/V2__reference_data.sql; edit the migration, then regenerate.\n\n"
            + source
            + "\n",
        )

    def test_migrations_are_versioned_and_ordered(self):
        names = [path.name for path in sorted(MIGRATIONS.glob("V*__*.sql"), key=version_order)]
        self.assertEqual(
            names,
            [
                "V1__initial_schema.sql",
                "V2__reference_data.sql",
                "V3__token_revocation.sql",
                "V4__report_private_details_and_custody_policy.sql",
                "V5__reported_location_description.sql",
                "V6__lost_recovery_history.sql",
                "V7__claim_workflow_constraints_and_responses.sql",
                "V8__matching_review_and_handover_workflows.sql",
                "V9__university_profiles_locations_and_staff.sql",
                "V10__reliability_matching_and_notification_constraints.sql",
                "V11__visual_and_contextual_matching.sql",
                "V12__image_origin_and_default_provenance.sql",
                "V13__unknown_event_location.sql",
                "V14__claim_declarations.sql",
                "V15__custody_previous_state.sql",
                "V16__clean_sample_data_wording.sql",
                "V17__session_invalidation_and_report_expiry.sql",
            ],
        )

    def test_v17_supports_session_invalidation_and_report_expiry(self):
        migration = (MIGRATIONS / "V17__session_invalidation_and_report_expiry.sql").read_text(encoding="utf-8")
        for expected in (
            "ALTER TABLE users",
            "ADD COLUMN auth_version INT UNSIGNED NOT NULL DEFAULT 0 AFTER account_status",
            "ALTER TABLE item_reports",
            "ADD COLUMN expiry_warning_sent_at DATETIME(6) NULL AFTER expires_at",
            "ADD KEY ix_reports_expiry (publication_status, expires_at)",
        ):
            self.assertIn(expected, migration)
        self.assertNotRegex(migration, r"(?i)\b(drop|delete|truncate)\b")

    def test_v13_supports_explicit_unknown_event_location(self):
        migration = (MIGRATIONS / "V13__unknown_event_location.sql").read_text(encoding="utf-8")
        for expected in (
            "ADD COLUMN event_location_unknown BOOLEAN NOT NULL DEFAULT FALSE",
            "MODIFY COLUMN event_location_description VARCHAR(200) NULL",
            "chk_reports_event_location",
            "event_location_unknown = TRUE",
            "event_location_id IS NULL",
            "event_location_description IS NULL",
        ):
            self.assertIn(expected, migration)
        self.assertNotRegex(migration, r"(?i)(password|jwt_secret|bootstrap_secret)\s*=")

    def test_v14_claim_declarations(self):
        migration = (MIGRATIONS / "V14__claim_declarations.sql").read_text(encoding="utf-8")
        for expected in (
            "CREATE TABLE claim_declarations",
            "claim_id BIGINT UNSIGNED NOT NULL",
            "claimant_id BIGINT UNSIGNED NOT NULL",
            "declaration_version VARCHAR(32) NOT NULL",
            "declaration_text TEXT NOT NULL",
            "typed_signature VARCHAR(160) NOT NULL",
            "accepted_at DATETIME(6)",
            "uq_claim_declarations_claim (claim_id)",
            "FOREIGN KEY (claim_id, claimant_id)",
            "REFERENCES claims (claim_id, claimant_id)",
            "CHECK (CHAR_LENGTH(TRIM(typed_signature)) > 0)",
        ):
            self.assertIn(expected, migration)
        self.assertNotRegex(migration, r"(?i)legally binding")

    def test_v15_custody_previous_state_is_recorded_and_backfilled(self):
        migration = (MIGRATIONS / "V15__custody_previous_state.sql").read_text(encoding="utf-8")
        for expected in (
            "previous_arrangement_id BIGINT UNSIGNED NULL",
            "previous_storage_location_id BIGINT UNSIGNED NULL",
            "previous_custodian_user_id BIGINT UNSIGNED NULL",
            "fk_custody_previous_arrangement",
            "fk_custody_previous_location",
            "fk_custody_previous_custodian",
            "LAG(arrangement_id) OVER",
            "LAG(storage_location_id) OVER",
            "LAG(custodian_user_id) OVER",
        ):
            self.assertIn(expected, migration)

    def test_v16_cleans_sample_data_wording_without_touching_user_rows(self):
        migration = (MIGRATIONS / "V16__clean_sample_data_wording.sql").read_text(encoding="utf-8")
        for expected in (
            "not a real person",
            "WHERE user_id BETWEEN 9001 AND 9099",
            "the demonstration library storage point",
            "WHERE report_id BETWEEN 8001 AND 8099",
            "WHERE claim_id BETWEEN 6001 AND 6099",
            "INSERT INTO claim_declarations",
            "NOT EXISTS (",
        ):
            self.assertIn(expected, migration)
        self.assertIn("AND setting_value LIKE '%demonstration%';", migration)
        self.assertIn("AND reason = 'Recovered through a completed demonstration handover.';", migration)
        demo_seed = (ROOT / "demo_seed.sql").read_text(encoding="utf-8")
        for phrase in (
            "not a real person",
            "Demonstration administrator account",
            "DEMO PRIVATE",
            "(demonstration location)",
        ):
            self.assertNotIn(phrase, demo_seed)
        self.assertRegex(demo_seed, r"DELETE FROM claim_declarations")

    def test_v12_distinguishes_uploaded_images_from_default_placeholders(self):
        migration = (
            MIGRATIONS / "V12__image_origin_and_default_provenance.sql"
        ).read_text(encoding="utf-8")
        for expected in (
            "ADD COLUMN image_origin VARCHAR(20) NOT NULL DEFAULT 'USER_UPLOAD'",
            "ix_item_images_report_origin",
            "CHECK (image_origin IN ('USER_UPLOAD', 'DEFAULT'))",
        ):
            self.assertIn(expected, migration)
        self.assertNotRegex(migration, r"(?i)(password|jwt_secret|bootstrap_secret)\s*=")

    def test_v11_visual_and_contextual_matching(self):
        migration = (
            MIGRATIONS / "V11__visual_and_contextual_matching.sql"
        ).read_text(encoding="utf-8")
        for expected in (
            "'IMAGE'",
            "matching.weight.image",
            "matching.weight.description",
            "matching.weight.characteristics",
            "UPDATE system_settings SET setting_value = 'rules-v3'",
            "current_snapshot = FALSE",
        ):
            self.assertIn(expected, migration)
        self.assertNotRegex(migration, r"(?i)(password|jwt_secret|bootstrap_secret)\s*=")

    def test_v10_notification_dedupe_current_match_and_characteristic_factor(self):
        migration = (
            MIGRATIONS / "V10__reliability_matching_and_notification_constraints.sql"
        ).read_text(encoding="utf-8")
        for expected in (
            "ADD COLUMN dedupe_key VARCHAR(191)",
            "uq_notifications_recipient_dedupe",
            "uq_match_current_pair",
            "current_pair_key VARCHAR(160)",
            "CHARACTERISTICS",
            "matching.weight.characteristics",
            "matching.reconciled_version",
            "UPDATE system_settings SET setting_value = 'rules-v2'",
            "matching.weight.date",
            "matching.weight.location",
        ):
            self.assertIn(expected, migration)
        self.assertNotRegex(migration, r"(?i)(password|jwt_secret|bootstrap_secret)\s*=")

    def test_v9_university_profiles_locations_and_staff(self):
        migration = (
            MIGRATIONS / "V9__university_profiles_locations_and_staff.sql"
        ).read_text(encoding="utf-8")
        for expected in (
            "university_id VARCHAR(64)",
            "affiliation_type VARCHAR(24)",
            "department VARCHAR(160)",
            "verification_note VARCHAR(500)",
            "CREATE TABLE staff_storage_locations",
            "is_valuable BOOLEAN",
            "verification_status VARCHAR(16)",
            "safekeeping.valuable_guidance",
            "safekeeping.contact_instructions",
        ):
            self.assertIn(expected, migration)

    def test_schema_has_required_related_tables_and_foreign_keys(self):
        schema = (MIGRATIONS / "V1__initial_schema.sql").read_text(encoding="utf-8")
        declared = set(re.findall(r"CREATE TABLE\s+([a-z_]+)", schema, re.IGNORECASE))
        required = {
            "users",
            "roles",
            "user_roles",
            "item_reports",
            "lost_report_details",
            "found_report_details",
            "match_suggestions",
            "match_factors",
            "claims",
            "claim_evidence",
            "custody_events",
            "handover_records",
            "notifications",
            "audit_logs",
        }
        self.assertTrue(required.issubset(declared), required - declared)
        references = re.findall(r"REFERENCES\s+([a-z_]+)", schema, re.IGNORECASE)
        self.assertGreaterEqual(len(re.findall(r"FOREIGN KEY\s*\(", schema, re.IGNORECASE)), 20)
        self.assertTrue(set(references).issubset(declared), set(references) - declared)

    def test_reference_data_has_required_storage_workflows_without_accounts(self):
        seed = (MIGRATIONS / "V2__reference_data.sql").read_text(encoding="utf-8")
        for code in (
            "FINDER_HELD",
            "UNATTENDED_COLLECTION_POINT",
            "DESIGNATED_OFFICE",
        ):
            self.assertIn(code, seed)
        self.assertNotRegex(seed, r"INSERT\s+INTO\s+users\b")
        self.assertNotRegex(seed, r"(?i)(password|jwt_secret|bootstrap_secret)\s*=")

    def test_report_claim_and_handover_states_are_separate(self):
        schema = (MIGRATIONS / "V1__initial_schema.sql").read_text(encoding="utf-8")
        self.assertIn("publication_status", schema)
        self.assertIn("recovery_status", schema)
        self.assertIn("found_item_status", schema)
        self.assertIn("CREATE TABLE claims", schema)
        self.assertIn("CREATE TABLE custody_events", schema)
        self.assertIn("completed_report_id", schema)
        self.assertIn("uq_handover_one_completed_per_item", schema)

    def test_token_revocation_migration_stores_only_identifier_metadata(self):
        migration = (MIGRATIONS / "V3__token_revocation.sql").read_text(encoding="utf-8")
        for expected in (
            "CREATE TABLE revoked_tokens",
            "jti CHAR(36)",
            "user_id BIGINT UNSIGNED",
            "expires_at DATETIME",
            "FOREIGN KEY (user_id) REFERENCES users",
        ):
            self.assertIn(expected, migration)
        self.assertNotIn("token_value", migration)
        self.assertNotIn("jwt_secret", migration.lower())

    def test_found_private_details_and_reporter_custody_policy_are_migrated(self):
        migration = (
            MIGRATIONS / "V4__report_private_details_and_custody_policy.sql"
        ).read_text(encoding="utf-8")
        self.assertIn("ADD COLUMN private_identifiers TEXT NULL", migration)
        self.assertIn("ADD COLUMN reporter_may_be_custodian", migration)
        self.assertIn("WHERE arrangement_code = 'FINDER_HELD'", migration)

    def test_reporter_location_text_is_migrated_and_searchable(self):
        migration = (MIGRATIONS / "V5__reported_location_description.sql").read_text(
            encoding="utf-8"
        )
        self.assertIn("event_location_description VARCHAR(200)", migration)
        self.assertIn("FULLTEXT KEY ft_reports_public_text", migration)

    def test_lost_recovery_status_has_a_foreign_key_history(self):
        migration = (MIGRATIONS / "V6__lost_recovery_history.sql").read_text(
            encoding="utf-8"
        )
        self.assertIn("CREATE TABLE lost_recovery_history", migration)
        self.assertIn("REFERENCES lost_report_details (report_id)", migration)
        self.assertIn("CHECK (to_status IN ('OPEN', 'RECOVERED'))", migration)

    def test_claim_workflow_has_active_duplicate_guard_and_private_responses(self):
        migration = (
            MIGRATIONS / "V7__claim_workflow_constraints_and_responses.sql"
        ).read_text(encoding="utf-8")
        self.assertIn("uq_claims_active_claimant_per_report", migration)
        self.assertIn("uq_claim_id_claimant", migration)
        self.assertIn("CREATE TABLE claimant_responses", migration)
        self.assertIn("FOREIGN KEY (claim_id, claimant_id)", migration)

    def test_matching_snapshots_review_and_handover_scheduling_are_versioned(self):
        migration = (
            MIGRATIONS / "V8__matching_review_and_handover_workflows.sql"
        ).read_text(encoding="utf-8")
        for expected in (
            "source_fingerprint CHAR(64)",
            "current_snapshot BOOLEAN",
            "review_status VARCHAR(16)",
            "CREATE TABLE match_review_history",
            "matching.minimum_score",
            "matching.strong_score",
            "active_or_completed_report_id",
            "uq_handover_one_non_cancelled_per_item",
            "CREATE TABLE handover_status_history",
        ):
            self.assertIn(expected, migration)

    def test_v8_has_match_review_and_handover_history_foreign_keys(self):
        migration = (
            MIGRATIONS / "V8__matching_review_and_handover_workflows.sql"
        ).read_text(encoding="utf-8")
        for expected in (
            "CREATE TABLE match_review_history",
            "FOREIGN KEY (suggestion_id) REFERENCES match_suggestions",
            "CREATE TABLE handover_status_history",
            "FOREIGN KEY (handover_id) REFERENCES handover_records",
            "matching.minimum_score",
            "matching.strong_score",
        ):
            self.assertIn(expected, migration)

    def test_erd_entities_match_migration_tables(self):
        schema = "\n".join(
            path.read_text(encoding="utf-8")
            for path in sorted(MIGRATIONS.glob("V*__*.sql"), key=version_order)
            if not path.name.endswith("_reference_data.sql")
        )
        declared = {
            name.lower()
            for name in re.findall(r"CREATE TABLE\s+([a-z_]+)", schema, re.IGNORECASE)
        }
        design = (ROOT.parent / "docs" / "system-design" / "DATABASE_AND_DFD_PROPOSAL.md")
        text = design.read_text(encoding="utf-8")
        diagram = re.search(r"```mermaid\s+erDiagram\n(.*?)\n```", text, re.DOTALL)
        self.assertIsNotNone(diagram, "ER diagram is missing from the design document")
        represented = {
            name.lower()
            for name in re.findall(r"^    ([A-Z_]+) \{", diagram.group(1), re.MULTILINE)
        }
        self.assertEqual(declared, represented)

    def test_revised_dfd_routes_matches_and_storage_separately(self):
        design = (ROOT.parent / "docs" / "system-design" / "DATABASE_AND_DFD_PROPOSAL.md")
        text = design.read_text(encoding="utf-8")
        for flow in ("F09", "F49", "F50", "F52", "D8 Match Suggestions"):
            self.assertIn(flow, text)
        self.assertNotIn("F09: matching references/results to D2", text)


if __name__ == "__main__":
    unittest.main()
