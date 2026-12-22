package edu.university.lostfound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Applies the opt-in demonstration seed inside a transaction and rolls it back.
 * This keeps the shared integration-test database free of demo rows while still
 * proving that the documented seed is syntactically valid, idempotent, and
 * internally consistent.
 */
@SpringBootTest
class DemoSeedIntegrationTest {

    private static final Path DEMO_SEED = Path.of("..", "database", "demo_seed.sql");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void demonstrationSeedIsIdempotentAndKeepsRelationshipsConsistent() throws Exception {
        assertTrue(DEMO_SEED.toFile().isFile(), "Demo seed file was not found at " + DEMO_SEED);

        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.executeWithoutResult(status -> {
            status.setRollbackOnly();
            try {
                applySeed();
                assertSeedContent();
                applySeed();
                assertSeedContent();
            } catch (Exception exception) {
                throw new IllegalStateException("Demo seed could not be applied.", exception);
            }
        });
    }

    private void applySeed() throws Exception {
        Connection connection = DataSourceUtils.getConnection(jdbc.getDataSource());
        try {
            ScriptUtils.executeSqlScript(connection, new FileSystemResource(DEMO_SEED));
        } finally {
            DataSourceUtils.releaseConnection(connection, jdbc.getDataSource());
        }
    }

    private void assertSeedContent() {
        assertEquals(6, countRange("users", "user_id", 9001, 9099));
        assertEquals(20, countRange("item_reports", "report_id", 8001, 8099));
        assertEquals(9, countRange("lost_report_details", "report_id", 8001, 8099));
        assertEquals(11, countRange("found_report_details", "report_id", 8001, 8099));
        assertEquals(6, countRange("match_suggestions", "suggestion_id", 7001, 7099));
        assertEquals(6, countRange("claims", "claim_id", 6001, 6099));
        assertEquals(6, countRange("claim_declarations", "claim_id", 6001, 6099));
        assertEquals(4, countRange("handover_records", "handover_id", 5001, 5099));
        assertEquals(0, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM users
                WHERE user_id BETWEEN 9001 AND 9099
                  AND (LOWER(verification_note) LIKE '%demonstration%'
                       OR LOWER(verification_note) LIKE '%not a real person%')
                """,
                Integer.class));
        assertEquals(0, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM item_reports
                WHERE report_id BETWEEN 8001 AND 8099
                  AND LOWER(public_description) LIKE '%demonstration%'
                """,
                Integer.class));
        assertEquals(0, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM claims
                WHERE claim_id BETWEEN 6001 AND 6099
                  AND private_submission LIKE 'DEMO PRIVATE%'
                """,
                Integer.class));
        assertEquals(11, countRange("notifications", "notification_id", 3001, 3099));
        assertEquals(3, countRange("staff_storage_locations", "user_id", 9001, 9099));

        assertEquals(8, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM user_roles
                WHERE user_id BETWEEN 9001 AND 9099
                """,
                Integer.class));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM match_suggestions
                WHERE suggestion_id BETWEEN 7001 AND 7099 AND review_status = 'PENDING'
                """,
                Integer.class));
        assertEquals(2, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM match_suggestions
                WHERE suggestion_id BETWEEN 7001 AND 7099 AND current_snapshot = TRUE
                """,
                Integer.class));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM match_suggestions
                WHERE suggestion_id BETWEEN 7001 AND 7099 AND review_status = 'DISMISSED'
                """,
                Integer.class));
        assertEquals(0, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM match_suggestions ms
                JOIN item_reports lost ON lost.report_id = ms.lost_report_id
                JOIN item_reports found ON found.report_id = ms.found_report_id
                JOIN lost_report_details ld ON ld.report_id = lost.report_id
                JOIN found_report_details fd ON fd.report_id = found.report_id
                WHERE ms.suggestion_id BETWEEN 7001 AND 7099
                  AND ms.current_snapshot = TRUE
                  AND (
                      ms.algorithm_version <> 'rules-v3'
                      OR ms.score_snapshot < 45
                      OR lost.publication_status <> 'PUBLISHED'
                      OR found.publication_status <> 'PUBLISHED'
                      OR ld.recovery_status <> 'OPEN'
                      OR fd.found_item_status <> 'AVAILABLE'
                  )
                """,
                Integer.class));
        assertEquals(0, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM match_suggestions ms
                LEFT JOIN (
                    SELECT suggestion_id, COUNT(*) AS factor_count,
                           ROUND(SUM(contribution_points), 2) AS factor_total
                    FROM match_factors
                    WHERE suggestion_id BETWEEN 7001 AND 7099
                    GROUP BY suggestion_id
                ) factors ON factors.suggestion_id = ms.suggestion_id
                WHERE ms.suggestion_id BETWEEN 7001 AND 7099
                  AND (factors.factor_count <> 7 OR factors.factor_total <> ms.score_snapshot)
                """,
                Integer.class));
        assertEquals("PUBLISHED", jdbc.queryForObject(
                "SELECT publication_status FROM item_reports WHERE report_id = 8009",
                String.class));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM claims
                WHERE claim_id BETWEEN 6001 AND 6099 AND status = 'REJECTED'
                """,
                Integer.class));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM handover_records
                WHERE handover_id BETWEEN 5001 AND 5099 AND outcome = 'SCHEDULED'
                """,
                Integer.class));
        assertEquals(3, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM lost_report_details
                WHERE report_id BETWEEN 8001 AND 8099 AND recovery_status = 'RECOVERED'
                """,
                Integer.class));
        assertEquals(9001L, jdbc.queryForObject(
                "SELECT completed_by FROM admin_bootstrap_state WHERE singleton_id = 1",
                Long.class));

        List<String> emails = jdbc.queryForList(
                "SELECT email FROM users WHERE user_id BETWEEN 9001 AND 9099 ORDER BY user_id",
                String.class);
        assertEquals(6, emails.size());
        assertTrue(emails.stream().allMatch(email -> email.endsWith("@demo.lostfound.test")));

        String hash = jdbc.queryForObject(
                "SELECT password_hash FROM users WHERE user_id = 9001",
                String.class);
        assertNotNull(hash);
        assertTrue(passwordEncoder.matches("DemoPass!2026", hash),
                "Documented demo password must match the stored bcrypt hash.");

        assertEquals(0, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE (report_id IS NOT NULL) + (claim_id IS NOT NULL) + (suggestion_id IS NOT NULL) <> 1
                """,
                Integer.class));
        assertEquals(0, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE notification_id BETWEEN 3001 AND 3099 AND dedupe_key IS NULL
                """,
                Integer.class));
        assertEquals(11, jdbc.queryForObject(
                """
                SELECT COUNT(DISTINCT recipient_id, dedupe_key) FROM notifications
                WHERE notification_id BETWEEN 3001 AND 3099
                """,
                Integer.class));
        assertEquals(0, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications n
                LEFT JOIN match_suggestions ms ON ms.suggestion_id = n.suggestion_id
                LEFT JOIN item_reports lost ON lost.report_id = ms.lost_report_id
                LEFT JOIN item_reports found ON found.report_id = ms.found_report_id
                LEFT JOIN lost_report_details ld ON ld.report_id = lost.report_id
                LEFT JOIN found_report_details fd ON fd.report_id = found.report_id
                WHERE n.notification_id BETWEEN 3001 AND 3099
                  AND n.suggestion_id IS NOT NULL
                  AND (
                      ms.suggestion_id IS NULL
                      OR ms.current_snapshot = FALSE
                      OR ms.review_status NOT IN ('PENDING', 'CONFIRMED')
                      OR lost.publication_status <> 'PUBLISHED'
                      OR found.publication_status <> 'PUBLISHED'
                      OR ld.recovery_status <> 'OPEN'
                      OR fd.found_item_status <> 'AVAILABLE'
                  )
                """,
                Integer.class));
        assertEquals(0, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM found_report_details
                WHERE is_valuable = TRUE
                  AND report_id NOT IN (8010, 8014, 8020)
                """,
                Integer.class));
    }

    private int countRange(String table, String idColumn, long from, long to) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE " + idColumn + " BETWEEN ? AND ?",
                Integer.class,
                from,
                to);
        return count == null ? 0 : count;
    }
}
