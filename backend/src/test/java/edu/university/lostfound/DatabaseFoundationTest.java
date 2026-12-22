package edu.university.lostfound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class DatabaseFoundationTest {

    private static final String SCHEMA_NAME = "lost_found";

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate transactions;
    private Fixture fixture;

    @BeforeEach
    void createIsolatedFixture() {
        transactions = new TransactionTemplate(transactionManager);
        fixture = createFixture();
    }

    @AfterEach
    void removeFixture() {
        if (fixture == null) {
            return;
        }
        jdbc.update("DELETE FROM handover_records WHERE found_report_id = ?", fixture.reportId());
        jdbc.update("DELETE FROM revoked_tokens WHERE user_id IN (?, ?)",
                fixture.reporterId(), fixture.claimantId());
        jdbc.update("DELETE FROM claim_evidence WHERE claim_id = ?", fixture.claimId());
        jdbc.update("DELETE FROM claim_status_history WHERE claim_id = ?", fixture.claimId());
        jdbc.update("DELETE FROM claim_declarations WHERE claim_id = ?", fixture.claimId());
        jdbc.update("DELETE FROM claims WHERE claim_id = ?", fixture.claimId());
        jdbc.update("DELETE FROM custody_events WHERE found_report_id = ?", fixture.reportId());
        jdbc.update("DELETE FROM item_state_history WHERE found_report_id = ?", fixture.reportId());
        jdbc.update("DELETE FROM found_report_details WHERE report_id = ?", fixture.reportId());
        jdbc.update("DELETE FROM report_status_history WHERE report_id = ?", fixture.reportId());
        jdbc.update("DELETE FROM item_images WHERE report_id = ?", fixture.reportId());
        jdbc.update("DELETE FROM item_reports WHERE report_id = ?", fixture.reportId());
        jdbc.update("DELETE FROM user_roles WHERE user_id IN (?, ?)",
                fixture.reporterId(), fixture.claimantId());
        jdbc.update("DELETE FROM users WHERE user_id IN (?, ?)",
                fixture.reporterId(), fixture.claimantId());
    }

    @Test
    void applicationConnectsToMySqlAndFlywayAppliedAllMigrations() {
        String version = jdbc.queryForObject("SELECT VERSION()", String.class);
        assertNotNull(version);
        // The Compose bundle targets MySQL 8.4, while the public Railway deployment
        // runs MySQL 9.7; accept 8.4 or newer so the contract is not tied to one image.
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("^(\\d+)\\.(\\d+)\\.").matcher(version);
        assertTrue(matcher.find(), "Unexpected MySQL version format: " + version);
        int major = Integer.parseInt(matcher.group(1));
        int minor = Integer.parseInt(matcher.group(2));
        assertTrue(
                major > 9 || major == 9 || (major == 8 && minor >= 4),
                "Expected MySQL 8.4 or newer, got " + version);

        Integer applied = jdbc.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE success = TRUE",
                Integer.class);
        assertEquals(17, applied);
    }

    @Test
    void schemaContainsExpectedTablesForeignKeysAndIndexes() {
        Integer applicationTables = jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM information_schema.tables
                WHERE table_schema = DATABASE()
                  AND table_type = 'BASE TABLE'
                  AND table_name <> 'flyway_schema_history'
                """,
                Integer.class);
        assertEquals(33, applicationTables);

        Integer foreignKeys = jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM information_schema.key_column_usage
                WHERE table_schema = DATABASE()
                  AND referenced_table_name IS NOT NULL
                """,
                Integer.class);
        assertTrue(foreignKeys >= 20, "Expected enforced foreign keys, got " + foreignKeys);

        assertIndexExists("handover_records", "uq_handover_one_completed_per_item", "BTREE");
        assertIndexExists("item_reports", "ft_reports_public_text", "FULLTEXT");
        assertIndexExists("item_reports", "ix_reports_public_search", "BTREE");
        assertIndexExists("revoked_tokens", "ix_revoked_tokens_expiry", "BTREE");
        assertIndexExists("lost_recovery_history", "ix_lost_recovery_timeline", "BTREE");
        assertIndexExists("claims", "uq_claims_active_claimant_per_report", "BTREE");
        assertIndexExists("handover_records", "uq_handover_one_non_cancelled_per_item", "BTREE");
        assertIndexExists("match_suggestions", "uq_match_pair_version_fingerprint", "BTREE");
        assertIndexExists("match_suggestions", "uq_match_current_pair", "BTREE");
        assertIndexExists("notifications", "uq_notifications_recipient_dedupe", "BTREE");
        assertIndexExists("match_review_history", "ix_match_review_timeline", "BTREE");
        assertIndexExists("handover_status_history", "ix_handover_history_timeline", "BTREE");
        assertColumnExists("found_report_details", "private_identifiers");
        assertColumnExists("storage_arrangements", "reporter_may_be_custodian");
        assertColumnExists("item_reports", "event_location_description");
        assertColumnExists("match_suggestions", "source_fingerprint");
        assertColumnExists("match_suggestions", "current_snapshot");
        assertColumnExists("handover_records", "active_or_completed_report_id");
        assertColumnExists("match_suggestions", "review_status");
        assertColumnExists("match_suggestions", "current_pair_key");
        assertColumnExists("notifications", "dedupe_key");
        assertColumnExists("users", "university_id");
        assertColumnExists("users", "affiliation_type");
        assertColumnExists("users", "verified_by");
        assertColumnExists("campus_locations", "verification_status");
        assertColumnExists("found_report_details", "is_valuable");
        assertIndexExists("users", "uq_users_university_id", "BTREE");
        assertIndexExists("staff_storage_locations", "ix_staff_storage_location", "BTREE");
        assertColumnExists("item_images", "image_origin");
        assertIndexExists("item_images", "ix_item_images_report_origin", "BTREE");
        assertColumnExists("item_reports", "event_location_unknown");
        assertColumnExists("claim_declarations", "declaration_version");
        assertColumnExists("claim_declarations", "declaration_text");
        assertColumnExists("claim_declarations", "typed_signature");
        assertColumnExists("claim_declarations", "accepted_at");
        assertIndexExists("claim_declarations", "uq_claim_declarations_claim", "BTREE");
        assertIndexExists("claim_declarations", "ix_claim_declarations_claimant", "BTREE");
        assertColumnExists("custody_events", "previous_arrangement_id");
        assertColumnExists("custody_events", "previous_storage_location_id");
        assertColumnExists("custody_events", "previous_custodian_user_id");
        assertIndexExists("custody_events", "ix_custody_previous_arrangement", "BTREE");
        assertIndexExists("custody_events", "ix_custody_previous_location", "BTREE");
        assertIndexExists("custody_events", "ix_custody_previous_custodian", "BTREE");
        assertColumnExists("users", "auth_version");
        assertColumnExists("item_reports", "expiry_warning_sent_at");
        assertIndexExists("item_reports", "ix_reports_expiry", "BTREE");
    }

    @Test
    void referenceSeedDataHasRequiredRolesCategoriesAndSafekeepingArrangements() {
        assertEquals(3, countRows("roles"));
        assertEquals(6, countRows("categories"));
        assertEquals(3, countRows("storage_arrangements"));
        assertEquals(7, countRows("match_factor_types"));
        // 15 seeded settings plus the runtime configuration signature written by
        // the startup matching reconciliation.
        assertEquals(16, countRows("system_settings"));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM system_settings WHERE setting_key = 'matching.applied_configuration'",
                Integer.class));
        assertEquals("45", jdbc.queryForObject(
                "SELECT setting_value FROM system_settings WHERE setting_key = 'matching.minimum_score'",
                String.class));
        assertEquals("75", jdbc.queryForObject(
                "SELECT setting_value FROM system_settings WHERE setting_key = 'matching.strong_score'",
                String.class));
        assertEquals("rules-v3", jdbc.queryForObject(
                "SELECT setting_value FROM system_settings WHERE setting_key = 'matching.algorithm_version'",
                String.class));
        assertEquals("30", jdbc.queryForObject(
                "SELECT setting_value FROM system_settings WHERE setting_key = 'matching.weight.image'",
                String.class));
        assertEquals("15", jdbc.queryForObject(
                "SELECT setting_value FROM system_settings WHERE setting_key = 'matching.weight.characteristics'",
                String.class));
        assertEquals(1, countRows("admin_bootstrap_state"));
        assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE user_id IN (?, ?)",
                Integer.class,
                fixture.reporterId(),
                fixture.claimantId()),
                "This test's fixture users should exist");
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE email LIKE '%@demo.lostfound.test'",
                Integer.class),
                "Flyway reference seeds must not create demonstration accounts");
        assertEquals(0, jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM user_roles ur
                JOIN roles r ON r.role_id = ur.role_id
                WHERE r.role_code = 'ADMIN'
                """,
                Integer.class),
                "Reference seeds must not create an administrator account");
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM storage_arrangements WHERE arrangement_code = 'FINDER_HELD'",
                Integer.class));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM storage_arrangements WHERE arrangement_code = 'UNATTENDED_COLLECTION_POINT'",
                Integer.class));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM storage_arrangements WHERE arrangement_code = 'DESIGNATED_OFFICE'",
                Integer.class));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM storage_arrangements
                WHERE arrangement_code = 'FINDER_HELD' AND reporter_may_be_custodian = TRUE
                """,
                Integer.class));
    }

    @Test
    void foreignKeyAndCheckConstraintsRejectInvalidRows() {
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update(
                        "INSERT INTO lost_report_details (report_id, recovery_status) VALUES (?, 'OPEN')",
                        Long.MAX_VALUE));

        UncategorizedSQLException checkViolation = assertThrows(
                UncategorizedSQLException.class,
                () -> jdbc.update(
                        "UPDATE found_report_details SET found_item_status = 'NOT_A_REAL_STATE' WHERE report_id = ?",
                        fixture.reportId()));
        assertEquals(3819, checkViolation.getSQLException().getErrorCode());

        assertThrows(DuplicateKeyException.class,
                () -> jdbc.update(
                        "INSERT INTO users (email, password_hash, display_name) VALUES (?, ?, ?)",
                        "reporter-" + fixture.token() + "@example.test",
                        "test-only-not-a-login-hash",
                        "Duplicate email fixture"));

        UncategorizedSQLException unknownWithLocation = assertThrows(
                UncategorizedSQLException.class,
                () -> jdbc.update(
                        "UPDATE item_reports SET event_location_unknown = TRUE WHERE report_id = ?",
                        fixture.reportId()));
        assertEquals(3819, unknownWithLocation.getSQLException().getErrorCode());

        UncategorizedSQLException blankDeclaration = assertThrows(
                UncategorizedSQLException.class,
                () -> jdbc.update(
                        """
                        INSERT INTO claim_declarations
                            (claim_id, claimant_id, declaration_version, declaration_text, typed_signature)
                        VALUES (?, ?, '2026-12-v1', 'Declaration text', '   ')
                        """,
                        fixture.claimId(),
                        fixture.claimantId()));
        assertEquals(3819, blankDeclaration.getSQLException().getErrorCode());
    }

    @Test
    void claimUniquenessAndResponseForeignKeyAreEnforcedByMySql() {
        assertThrows(DuplicateKeyException.class, () -> jdbc.update(
                """
                INSERT INTO claims (found_report_id, claimant_id, status, private_submission)
                VALUES (?, ?, 'PENDING', 'Duplicate active claim database fixture')
                """,
                fixture.reportId(),
                fixture.claimantId()));

        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                """
                INSERT INTO claimant_responses (claim_id, claimant_id, response_text)
                VALUES (?, ?, 'A response from a user who is not the claimant')
                """,
                fixture.claimId(),
                fixture.reporterId()));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM claimant_responses WHERE claim_id = ?",
                Integer.class,
                fixture.claimId()));
    }

    @Test
    void onlyOneCompletedHandoverCanBeRecordedForAnItem() {
        insertCompletedHandover();

        assertThrows(DuplicateKeyException.class, this::insertCompletedHandover);
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM handover_records WHERE found_report_id = ? AND outcome = 'COMPLETED'",
                Integer.class,
                fixture.reportId()));
    }

    @Test
    void onlyOneActiveScheduledHandoverCanExistForAnItem() {
        insertScheduledHandover();
        assertThrows(DuplicateKeyException.class, this::insertScheduledHandover);
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM handover_records WHERE found_report_id = ? AND outcome = 'SCHEDULED'",
                Integer.class,
                fixture.reportId()));

        jdbc.update(
                "UPDATE handover_records SET outcome = 'CANCELLED' WHERE found_report_id = ? AND outcome = 'SCHEDULED'",
                fixture.reportId());
        insertScheduledHandover();
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM handover_records WHERE found_report_id = ? AND outcome = 'SCHEDULED'",
                Integer.class,
                fixture.reportId()));
    }

    @Test
    void concurrentCompletedHandoversAllowExactlyOneWinner() throws Exception {
        CyclicBarrier startTogether = new CyclicBarrier(2);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> attempt = () -> {
                try {
                    transactions.executeWithoutResult(status -> {
                        try {
                            startTogether.await(10, TimeUnit.SECONDS);
                        } catch (Exception exception) {
                            throw new IllegalStateException("Concurrent test did not synchronize", exception);
                        }
                        insertCompletedHandover();
                    });
                    return true;
                } catch (DuplicateKeyException expectedLoser) {
                    return false;
                }
            };

            Future<Boolean> first = workers.submit(attempt);
            Future<Boolean> second = workers.submit(attempt);
            int successes = (first.get(20, TimeUnit.SECONDS) ? 1 : 0)
                    + (second.get(20, TimeUnit.SECONDS) ? 1 : 0);

            assertEquals(1, successes, "Exactly one concurrent completion should commit");
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM handover_records WHERE found_report_id = ? AND outcome = 'COMPLETED'",
                    Integer.class,
                    fixture.reportId()));
        } finally {
            workers.shutdownNow();
        }
    }

    @Test
    void transactionRollbackRestoresStateAndRemovesHistory() {
        assertThrows(RollbackProbeException.class, () ->
                transactions.executeWithoutResult(status -> {
                    jdbc.update(
                            "UPDATE found_report_details SET found_item_status = 'RETURNED' WHERE report_id = ?",
                            fixture.reportId());
                    jdbc.update(
                            """
                            INSERT INTO item_state_history
                                (found_report_id, from_state, to_state, changed_by, reason)
                            VALUES (?, 'AVAILABLE', 'RETURNED', ?, 'rollback verification')
                            """,
                            fixture.reportId(),
                            fixture.reporterId());
                    throw new RollbackProbeException();
                }));

        assertEquals("AVAILABLE", jdbc.queryForObject(
                "SELECT found_item_status FROM found_report_details WHERE report_id = ?",
                String.class,
                fixture.reportId()));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM item_state_history WHERE found_report_id = ?",
                Integer.class,
                fixture.reportId()));
    }

    private Fixture createFixture() {
        String token = UUID.randomUUID().toString();
        long reporterId = insertUser("reporter-" + token + "@example.test", "Test Reporter");
        long claimantId = insertUser("claimant-" + token + "@example.test", "Test Claimant");
        long categoryId = jdbc.queryForObject(
                "SELECT category_id FROM categories WHERE category_code = 'OTHER'",
                Long.class);

        jdbc.update(
                """
                INSERT INTO item_reports
                    (report_kind, reporter_id, category_id, event_location_description,
                     title, public_description, publication_status)
                VALUES ('FOUND', ?, ?, 'Test campus location', 'Database test item', 'Synthetic fixture only', 'PUBLISHED')
                """,
                reporterId,
                categoryId);
        long reportId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);

        jdbc.update(
                "INSERT INTO found_report_details (report_id, found_item_status) VALUES (?, 'AVAILABLE')",
                reportId);
        jdbc.update(
                """
                INSERT INTO claims (found_report_id, claimant_id, status, private_submission)
                VALUES (?, ?, 'APPROVED', 'Synthetic database-test details; not real evidence')
                """,
                reportId,
                claimantId);
        long claimId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);

        return new Fixture(token, reporterId, claimantId, reportId, claimId);
    }

    private long insertUser(String email, String displayName) {
        jdbc.update(
                "INSERT INTO users (email, password_hash, display_name) VALUES (?, ?, ?)",
                email,
                "test-only-not-a-login-hash",
                displayName);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private void insertCompletedHandover() {
        jdbc.update(
                """
                INSERT INTO handover_records
                    (found_report_id, claim_id, recorded_by, outcome, completed_at, completion_notes)
                VALUES (?, ?, ?, 'COMPLETED', CURRENT_TIMESTAMP(6), 'Synthetic constraint test')
                """,
                fixture.reportId(),
                fixture.claimId(),
                fixture.reporterId());
    }

    private void insertScheduledHandover() {
        jdbc.update(
                """
                INSERT INTO handover_records
                    (found_report_id, claim_id, recorded_by, outcome, scheduled_at, collection_instructions)
                VALUES (?, ?, ?, 'SCHEDULED', DATE_ADD(CURRENT_TIMESTAMP(6), INTERVAL 1 DAY), 'Synthetic schedule')
                """,
                fixture.reportId(),
                fixture.claimId(),
                fixture.reporterId());
    }

    private int countRows(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    private void assertIndexExists(String table, String index, String type) {
        Integer count = jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM information_schema.statistics
                WHERE table_schema = DATABASE()
                  AND table_name = ?
                  AND index_name = ?
                  AND index_type = ?
                """,
                Integer.class,
                table,
                index,
                type);
        assertTrue(count > 0, "Missing " + type + " index " + index + " on " + table);
    }

    private void assertColumnExists(String table, String column) {
        Integer count = jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM information_schema.columns
                WHERE table_schema = DATABASE()
                  AND table_name = ?
                  AND column_name = ?
                """,
                Integer.class,
                table,
                column);
        assertTrue(count > 0, "Missing column " + column + " on " + table);
    }

    private record Fixture(
            String token,
            long reporterId,
            long claimantId,
            long reportId,
            long claimId) {
    }

    private static final class RollbackProbeException extends RuntimeException {
    }
}
