package edu.university.lostfound.review;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import edu.university.lostfound.claims.AdminClaimSummaryResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Read-only queries used by the administrative review screens. They collect
 * the report, user, claim and match context that an administrator needs before
 * making a moderation, claim or custody decision.
 */
@Repository
public class ReviewRepository {

    private final JdbcTemplate jdbc;

    public ReviewRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<ReviewUserSummary> findUser(long userId) {
        return jdbc.query(
                        """
                        SELECT user_id, display_name, email, university_id, affiliation_type,
                               department, affiliation_status, account_status
                        FROM users
                        WHERE user_id = ?
                        """,
                        (resultSet, rowNumber) -> new ReviewUserSummary(
                                resultSet.getLong("user_id"),
                                resultSet.getString("display_name"),
                                resultSet.getString("email"),
                                resultSet.getString("university_id"),
                                resultSet.getString("affiliation_type"),
                                resultSet.getString("department"),
                                resultSet.getString("affiliation_status"),
                                resultSet.getString("account_status"),
                                List.of()),
                        userId)
                .stream()
                .findFirst()
                .map(user -> new ReviewUserSummary(
                        user.userId(),
                        user.displayName(),
                        user.email(),
                        user.universityId(),
                        user.affiliationType(),
                        user.department(),
                        user.affiliationStatus(),
                        user.accountStatus(),
                        jdbc.queryForList(
                                """
                                SELECT r.role_code
                                FROM user_roles ur
                                JOIN roles r ON r.role_id = ur.role_id
                                WHERE ur.user_id = ?
                                ORDER BY r.role_code
                                """,
                                String.class,
                                userId)));
    }

    public Optional<ReportLabels> reportLabels(long reportId) {
        return jdbc.query(
                        """
                        SELECT c.display_name AS category_name, cl.display_name AS location_name
                        FROM item_reports r
                        JOIN categories c ON c.category_id = r.category_id
                        LEFT JOIN campus_locations cl ON cl.location_id = r.event_location_id
                        WHERE r.report_id = ?
                        """,
                        (resultSet, rowNumber) -> new ReportLabels(
                                resultSet.getString("category_name"),
                                resultSet.getString("location_name")),
                        reportId)
                .stream()
                .findFirst();
    }

    public List<ReportStatusHistoryResponse> reportStatusHistory(long reportId) {
        return jdbc.query(
                """
                SELECT h.history_id, h.from_status, h.to_status, h.changed_by,
                       u.display_name AS changed_by_name, h.reason, h.changed_at
                FROM report_status_history h
                LEFT JOIN users u ON u.user_id = h.changed_by
                WHERE h.report_id = ?
                ORDER BY h.changed_at ASC, h.history_id ASC
                """,
                (resultSet, rowNumber) -> new ReportStatusHistoryResponse(
                        resultSet.getLong("history_id"),
                        resultSet.getString("from_status"),
                        resultSet.getString("to_status"),
                        nullableLong(resultSet, "changed_by"),
                        resultSet.getString("changed_by_name"),
                        resultSet.getString("reason"),
                        localDateTime(resultSet.getTimestamp("changed_at"))),
                reportId);
    }

    public List<AdminClaimSummaryResponse> claimsForReport(long foundReportId) {
        return jdbc.query(
                """
                SELECT c.claim_id, c.found_report_id, r.title, c.claimant_id, u.display_name,
                       c.status, c.created_at, c.updated_at
                FROM claims c
                JOIN item_reports r ON r.report_id = c.found_report_id
                JOIN users u ON u.user_id = c.claimant_id
                WHERE c.found_report_id = ?
                ORDER BY c.created_at ASC, c.claim_id ASC
                """,
                (resultSet, rowNumber) -> new AdminClaimSummaryResponse(
                        resultSet.getLong("claim_id"),
                        resultSet.getLong("found_report_id"),
                        resultSet.getString("title"),
                        resultSet.getLong("claimant_id"),
                        resultSet.getString("display_name"),
                        resultSet.getString("status"),
                        localDateTime(resultSet.getTimestamp("created_at")),
                        localDateTime(resultSet.getTimestamp("updated_at"))),
                foundReportId);
    }

    public List<MatchRow> matchesForReport(long reportId) {
        return jdbc.query(
                """
                SELECT ms.suggestion_id, ms.lost_report_id, lost.title AS lost_title,
                       ms.found_report_id, found.title AS found_title,
                       ms.score_snapshot, ms.review_status, ms.current_snapshot, ms.created_at
                FROM match_suggestions ms
                JOIN item_reports lost ON lost.report_id = ms.lost_report_id
                JOIN item_reports found ON found.report_id = ms.found_report_id
                WHERE ms.lost_report_id = ? OR ms.found_report_id = ?
                ORDER BY ms.current_snapshot DESC, ms.score_snapshot DESC, ms.suggestion_id DESC
                LIMIT 25
                """,
                (resultSet, rowNumber) -> new MatchRow(
                        resultSet.getLong("suggestion_id"),
                        resultSet.getLong("lost_report_id"),
                        resultSet.getString("lost_title"),
                        resultSet.getLong("found_report_id"),
                        resultSet.getString("found_title"),
                        resultSet.getBigDecimal("score_snapshot"),
                        resultSet.getString("review_status"),
                        resultSet.getBoolean("current_snapshot"),
                        localDateTime(resultSet.getTimestamp("created_at"))),
                reportId,
                reportId);
    }

    public BigDecimal strongScoreThreshold() {
        List<String> values = new ArrayList<>(jdbc.queryForList(
                "SELECT setting_value FROM system_settings WHERE setting_key = 'matching.strong_score'",
                String.class));
        if (values.isEmpty() || values.getFirst() == null || values.getFirst().isBlank()) {
            return new BigDecimal("75");
        }
        return new BigDecimal(values.getFirst().trim());
    }

    private Long nullableLong(java.sql.ResultSet resultSet, String column) throws java.sql.SQLException {
        long value = resultSet.getLong(column);
        return resultSet.wasNull() ? null : value;
    }

    private LocalDateTime localDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    public record ReportLabels(String categoryName, String locationName) {
    }

    public record MatchRow(
            long suggestionId,
            long lostReportId,
            String lostTitle,
            long foundReportId,
            String foundTitle,
            BigDecimal score,
            String reviewStatus,
            boolean currentSnapshot,
            LocalDateTime createdAt) {
    }
}
