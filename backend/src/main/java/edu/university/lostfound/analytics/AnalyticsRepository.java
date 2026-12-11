package edu.university.lostfound.analytics;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AnalyticsRepository {

    private final JdbcTemplate jdbc;

    public AnalyticsRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public AnalyticsOverviewResponse overview() {
        return jdbc.queryForObject(
                """
                SELECT
                    (SELECT COUNT(*) FROM users) AS total_users,
                    (SELECT COUNT(*) FROM item_reports
                     WHERE publication_status = 'PUBLISHED') AS published_reports,
                    (SELECT COUNT(*) FROM item_reports
                     WHERE publication_status = 'PUBLISHED' AND report_kind = 'LOST') AS lost_reports,
                    (SELECT COUNT(*) FROM item_reports
                     WHERE publication_status = 'PUBLISHED' AND report_kind = 'FOUND') AS found_reports,
                    (SELECT COUNT(*) FROM claims
                     WHERE status IN ('PENDING', 'UNDER_REVIEW', 'ADDITIONAL_INFO_REQUESTED')) AS open_claims,
                    (SELECT COUNT(*) FROM claims WHERE status = 'APPROVED') AS approved_claims,
                    (SELECT COUNT(*) FROM handover_records WHERE outcome = 'SCHEDULED') AS scheduled_handovers,
                    (SELECT COUNT(*) FROM handover_records WHERE outcome = 'COMPLETED') AS completed_handovers,
                    (SELECT COUNT(*) FROM found_report_details f
                     JOIN item_reports r ON r.report_id = f.report_id
                     WHERE f.found_item_status = 'AVAILABLE'
                       AND r.publication_status = 'PUBLISHED') AS available_found_items,
                    (SELECT COUNT(*) FROM found_report_details
                     WHERE found_item_status = 'RETURNED') AS returned_found_items
                """,
                (resultSet, rowNumber) -> new AnalyticsOverviewResponse(
                        resultSet.getLong("total_users"),
                        resultSet.getLong("published_reports"),
                        resultSet.getLong("lost_reports"),
                        resultSet.getLong("found_reports"),
                        resultSet.getLong("open_claims"),
                        resultSet.getLong("approved_claims"),
                        resultSet.getLong("scheduled_handovers"),
                        resultSet.getLong("completed_handovers"),
                        resultSet.getLong("available_found_items"),
                        resultSet.getLong("returned_found_items")));
    }

    public List<CategoryReportCountResponse> reportsByCategory() {
        return jdbc.query(
                """
                SELECT c.category_id, c.category_code, c.display_name,
                       COALESCE(SUM(CASE WHEN r.report_kind = 'LOST' THEN 1 ELSE 0 END), 0) AS lost_count,
                       COALESCE(SUM(CASE WHEN r.report_kind = 'FOUND' THEN 1 ELSE 0 END), 0) AS found_count,
                       COUNT(r.report_id) AS total_count
                FROM categories c
                LEFT JOIN item_reports r
                       ON r.category_id = c.category_id
                      AND r.publication_status = 'PUBLISHED'
                GROUP BY c.category_id, c.category_code, c.display_name
                ORDER BY total_count DESC, c.display_name ASC
                """,
                (resultSet, rowNumber) -> new CategoryReportCountResponse(
                        resultSet.getLong("category_id"),
                        resultSet.getString("category_code"),
                        resultSet.getString("display_name"),
                        resultSet.getLong("lost_count"),
                        resultSet.getLong("found_count"),
                        resultSet.getLong("total_count")));
    }

    public List<ReportStatusCountResponse> reportsByStatus() {
        return jdbc.query(
                """
                SELECT publication_status, COUNT(*) AS report_count
                FROM item_reports
                GROUP BY publication_status
                ORDER BY publication_status
                """,
                (resultSet, rowNumber) -> new ReportStatusCountResponse(
                        resultSet.getString("publication_status"),
                        resultSet.getLong("report_count")));
    }

    public List<ClaimStatusCountResponse> claimsByStatus() {
        return jdbc.query(
                """
                SELECT status, COUNT(*) AS claim_count
                FROM claims
                GROUP BY status
                ORDER BY status
                """,
                (resultSet, rowNumber) -> new ClaimStatusCountResponse(
                        resultSet.getString("status"),
                        resultSet.getLong("claim_count")));
    }

    public List<HandoverOutcomeCountResponse> handoversByOutcome() {
        return jdbc.query(
                """
                SELECT outcome, COUNT(*) AS handover_count
                FROM handover_records
                GROUP BY outcome
                ORDER BY outcome
                """,
                (resultSet, rowNumber) -> new HandoverOutcomeCountResponse(
                        resultSet.getString("outcome"),
                        resultSet.getLong("handover_count")));
    }

    public List<ActivityRow> activity(LocalDateTime since) {
        return jdbc.query(
                """
                SELECT activity_date,
                       SUM(reports_created) AS reports_created,
                       SUM(claims_submitted) AS claims_submitted,
                       SUM(handovers_completed) AS handovers_completed,
                       SUM(matches_created) AS matches_created
                FROM (
                    SELECT DATE(created_at) AS activity_date,
                           COUNT(*) AS reports_created, 0 AS claims_submitted,
                           0 AS handovers_completed, 0 AS matches_created
                    FROM item_reports
                    WHERE created_at >= ?
                    GROUP BY DATE(created_at)
                    UNION ALL
                    SELECT DATE(created_at), 0, COUNT(*), 0, 0
                    FROM claims
                    WHERE created_at >= ?
                    GROUP BY DATE(created_at)
                    UNION ALL
                    SELECT DATE(completed_at), 0, 0, COUNT(*), 0
                    FROM handover_records
                    WHERE outcome = 'COMPLETED' AND completed_at >= ?
                    GROUP BY DATE(completed_at)
                    UNION ALL
                    SELECT DATE(created_at), 0, 0, 0, COUNT(*)
                    FROM match_suggestions
                    WHERE created_at >= ?
                    GROUP BY DATE(created_at)
                ) activity
                GROUP BY activity_date
                ORDER BY activity_date
                """,
                (resultSet, rowNumber) -> new ActivityRow(
                        resultSet.getDate("activity_date").toLocalDate(),
                        resultSet.getLong("reports_created"),
                        resultSet.getLong("claims_submitted"),
                        resultSet.getLong("handovers_completed"),
                        resultSet.getLong("matches_created")),
                since,
                since,
                since,
                since);
    }

    public record ActivityRow(
            LocalDate date,
            long reportsCreated,
            long claimsSubmitted,
            long handoversCompleted,
            long matchesCreated) {
    }
}
