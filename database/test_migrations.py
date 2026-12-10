"""Static contract checks for migration files and generated SQL snapshots.

These checks do not replace applying the migrations to a real MySQL server.
"""

import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent
MIGRATIONS = ROOT / "migrations"


class MigrationContractTests(unittest.TestCase):
    def test_schema_snapshot_matches_all_ddl_migrations(self):
        sources = [
            path
            for path in sorted(MIGRATIONS.glob("V*__*.sql"))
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
        names = sorted(path.name for path in MIGRATIONS.glob("V*__*.sql"))
        self.assertEqual(
            names,
            [
                "V1__initial_schema.sql",
                "V2__reference_data.sql",
                "V3__token_revocation.sql",
            ],
        )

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

    def test_erd_entities_match_migration_tables(self):
        schema = "\n".join(
            path.read_text(encoding="utf-8")
            for path in sorted(MIGRATIONS.glob("V*__*.sql"))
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
