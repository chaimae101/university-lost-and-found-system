package edu.university.lostfound.matches;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import edu.university.lostfound.reports.ReportImageOrigin;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class MatchingRepository {

    private final JdbcTemplate jdbc;

    public MatchingRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<MatchingReport> findReport(long reportId) {
        return jdbc.query(
                        matchingReportSelect() + "WHERE r.report_id = ?",
                        (resultSet, rowNumber) -> mapReport(resultSet),
                        reportId)
                .stream()
                .findFirst();
    }

    public List<Long> findRecomputableReportIds() {
        return jdbc.queryForList(
                """
                SELECT r.report_id
                FROM item_reports r
                LEFT JOIN lost_report_details l ON l.report_id = r.report_id
                LEFT JOIN found_report_details f ON f.report_id = r.report_id
                WHERE r.publication_status = 'PUBLISHED'
                  AND (r.expires_at IS NULL OR r.expires_at > CURRENT_TIMESTAMP(6))
                  AND (
                      (r.report_kind = 'LOST' AND l.recovery_status = 'OPEN')
                      OR (r.report_kind = 'FOUND' AND f.found_item_status = 'AVAILABLE')
                  )
                ORDER BY r.report_id
                """,
                Long.class);
    }

    public Optional<String> findSetting(String key) {
        return jdbc.query(
                        "SELECT setting_value FROM system_settings WHERE setting_key = ?",
                        (resultSet, rowNumber) -> resultSet.getString("setting_value"),
                        key)
                .stream()
                .findFirst();
    }

    public void updateSetting(String key, String value) {
        jdbc.update(
                """
                INSERT INTO system_settings (setting_key, setting_value)
                VALUES (?, ?)
                ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value)
                """,
                key,
                value);
    }

    public List<MatchingReport> findEligibleOpponents(MatchingReport source) {
        String otherKind = "LOST".equals(source.reportKind()) ? "FOUND" : "LOST";
        return jdbc.query(
                matchingReportSelect()
                        + """
                          WHERE r.report_kind = ?
                            AND r.report_id <> ?
                            AND r.reporter_id <> ?
                            AND r.publication_status = 'PUBLISHED'
                            AND (r.expires_at IS NULL OR r.expires_at > CURRENT_TIMESTAMP(6))
                            AND (
                                (r.report_kind = 'LOST' AND l.recovery_status = 'OPEN')
                                OR (r.report_kind = 'FOUND' AND f.found_item_status = 'AVAILABLE')
                            )
                          ORDER BY r.report_id
                          """,
                (resultSet, rowNumber) -> mapReport(resultSet),
                otherKind,
                source.reportId(),
                source.reporterId());
    }

    public void deactivateCurrentSnapshots(long reportId) {
        jdbc.update(
                """
                UPDATE match_suggestions
                SET current_snapshot = FALSE
                WHERE current_snapshot = TRUE
                  AND (lost_report_id = ? OR found_report_id = ?)
                """,
                reportId,
                reportId);
    }

    public Activation activateOrCreate(
            MatchingReport lost,
            MatchingReport found,
            String algorithmVersion,
            String sourceFingerprint,
            RuleBasedMatchScorer.ScoreResult score) {
        Optional<Long> existing = findSuggestionId(
                lost.reportId(),
                found.reportId(),
                algorithmVersion,
                sourceFingerprint);
        if (existing.isPresent()) {
            activateExisting(existing.get(), lost, found, algorithmVersion);
            return new Activation(existing.get(), false);
        }

        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                long suggestionId = insertSuggestion(
                        lost, found, algorithmVersion, sourceFingerprint, score);
                return new Activation(suggestionId, true);
            } catch (org.springframework.dao.DuplicateKeyException concurrentInsert) {
                Optional<Long> winner = findSuggestionId(
                        lost.reportId(),
                        found.reportId(),
                        algorithmVersion,
                        sourceFingerprint);
                if (winner.isPresent()) {
                    activateExisting(winner.get(), lost, found, algorithmVersion);
                    return new Activation(winner.get(), false);
                }
                Optional<Long> currentWinner = findCurrentSuggestionId(
                        lost.reportId(),
                        found.reportId(),
                        algorithmVersion);
                if (attempt == 0) {
                    // A concurrent transaction committed a different snapshot for this
                    // pair. Retire that stale current row and store this newer
                    // evaluation instead of presenting the older score as current.
                    currentWinner.ifPresent(suggestionId -> jdbc.update(
                            "UPDATE match_suggestions SET current_snapshot = FALSE WHERE suggestion_id = ?",
                            suggestionId));
                    continue;
                }
                if (currentWinner.isPresent()) {
                    return new Activation(currentWinner.get(), false);
                }
                throw concurrentInsert;
            }
        }
        throw new IllegalStateException("Could not store the match suggestion after a concurrent update.");
    }

    private long insertSuggestion(
            MatchingReport lost,
            MatchingReport found,
            String algorithmVersion,
            String sourceFingerprint,
            RuleBasedMatchScorer.ScoreResult score) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    """
                    INSERT INTO match_suggestions
                        (lost_report_id, found_report_id, algorithm_version,
                         source_fingerprint, score_snapshot, current_snapshot, review_status)
                    VALUES (?, ?, ?, ?, ?, TRUE, 'PENDING')
                    """,
                    Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, lost.reportId());
            statement.setLong(2, found.reportId());
            statement.setString(3, algorithmVersion);
            statement.setString(4, sourceFingerprint);
            statement.setBigDecimal(5, score.score());
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("The database did not return a match suggestion identifier.");
        }
        long suggestionId = key.longValue();
        insertFactors(suggestionId, score.factors());
        return suggestionId;
    }

    private void activateExisting(
            long suggestionId,
            MatchingReport lost,
            MatchingReport found,
            String algorithmVersion) {
        try {
            jdbc.update(
                    "UPDATE match_suggestions SET current_snapshot = TRUE WHERE suggestion_id = ?",
                    suggestionId);
        } catch (org.springframework.dao.DuplicateKeyException concurrentActivation) {
            jdbc.update(
                    """
                    UPDATE match_suggestions
                    SET current_snapshot = FALSE
                    WHERE current_snapshot = TRUE
                      AND lost_report_id = ? AND found_report_id = ?
                      AND algorithm_version = ? AND suggestion_id <> ?
                    """,
                    lost.reportId(),
                    found.reportId(),
                    algorithmVersion,
                    suggestionId);
            jdbc.update(
                    "UPDATE match_suggestions SET current_snapshot = TRUE WHERE suggestion_id = ?",
                    suggestionId);
        }
    }

    public MatchingSettingsRow matchingSettings() {
        Map<String, String> settings = jdbc.query(
                "SELECT setting_key, setting_value FROM system_settings WHERE setting_key LIKE 'matching.%'",
                resultSet -> {
                    Map<String, String> values = new java.util.HashMap<>();
                    while (resultSet.next()) {
                        values.put(resultSet.getString("setting_key"), resultSet.getString("setting_value"));
                    }
                    return values;
                });
        return new MatchingSettingsRow(
                required(settings, "matching.algorithm_version"),
                decimal(settings, "matching.minimum_score"),
                decimal(settings, "matching.strong_score"),
                decimal(settings, "matching.weight.image"),
                decimal(settings, "matching.weight.category"),
                decimal(settings, "matching.weight.name"),
                decimal(settings, "matching.weight.description"),
                decimal(settings, "matching.weight.characteristics"),
                decimal(settings, "matching.weight.date"),
                decimal(settings, "matching.weight.location"));
    }

    public void updateThresholds(long actorId, String minimumScore, String strongScore) {
        jdbc.update(
                """
                UPDATE system_settings
                SET setting_value = ?, updated_by = ?
                WHERE setting_key = 'matching.minimum_score'
                """,
                minimumScore,
                actorId);
        jdbc.update(
                """
                UPDATE system_settings
                SET setting_value = ?, updated_by = ?
                WHERE setting_key = 'matching.strong_score'
                """,
                strongScore,
                actorId);
    }

    public void auditSettings(long actorId, String summary) {
        jdbc.update(
                """
                INSERT INTO audit_logs (actor_id, action_code, resource_type, resource_id, event_summary)
                VALUES (?, 'MATCH_SETTINGS_CHANGED', 'MATCH_SETTINGS', NULL, ?)
                """,
                actorId,
                summary);
    }

    public Optional<MatchSuggestionRow> findSuggestion(long suggestionId, boolean forUpdate) {
        String sql = """
                SELECT suggestion_id, lost_report_id, found_report_id, algorithm_version,
                       source_fingerprint, current_snapshot, score_snapshot, review_status,
                       reviewed_by, reviewed_at, created_at
                FROM match_suggestions
                WHERE suggestion_id = ?
                """ + (forUpdate ? "FOR UPDATE" : "");
        return jdbc.query(
                        sql,
                        (resultSet, rowNumber) -> mapSuggestion(resultSet),
                        suggestionId)
                .stream()
                .findFirst();
    }

    /** Batch lookup used by match lists to avoid one query per row. */
    public Map<Long, MatchSuggestionRow> findSuggestions(Collection<Long> suggestionIds) {
        if (suggestionIds == null || suggestionIds.isEmpty()) {
            return Map.of();
        }
        String sql = """
                SELECT suggestion_id, lost_report_id, found_report_id, algorithm_version,
                       source_fingerprint, current_snapshot, score_snapshot, review_status,
                       reviewed_by, reviewed_at, created_at
                FROM match_suggestions
                WHERE suggestion_id IN (%s)
                """.formatted(placeholders(suggestionIds.size()));
        return jdbc.query(sql, resultSet -> {
            Map<Long, MatchSuggestionRow> rows = new HashMap<>();
            while (resultSet.next()) {
                MatchSuggestionRow row = mapSuggestion(resultSet);
                rows.put(row.suggestionId(), row);
            }
            return rows;
        }, suggestionIds.toArray());
    }

    /** Batch lookup of matching reports, including their uploaded-photo metadata. */
    public Map<Long, MatchingReport> findReports(Collection<Long> reportIds) {
        if (reportIds == null || reportIds.isEmpty()) {
            return Map.of();
        }
        String sql = matchingReportSelect()
                + "WHERE r.report_id IN (" + placeholders(reportIds.size()) + ")";
        return jdbc.query(sql, resultSet -> {
            Map<Long, MatchingReport> rows = new HashMap<>();
            while (resultSet.next()) {
                MatchingReport report = mapReport(resultSet);
                rows.put(report.reportId(), report);
            }
            return rows;
        }, reportIds.toArray());
    }

    /** Batch lookup of factor rows grouped by suggestion id. */
    public Map<Long, List<MatchFactorResponse>> factorsBySuggestion(Collection<Long> suggestionIds) {
        if (suggestionIds == null || suggestionIds.isEmpty()) {
            return Map.of();
        }
        String sql = """
                SELECT mf.suggestion_id, mf.factor_code, ft.display_name,
                       mf.contribution_points, mf.explanation_code
                FROM match_factors mf
                JOIN match_factor_types ft ON ft.factor_code = mf.factor_code
                WHERE mf.suggestion_id IN (%s)
                ORDER BY mf.suggestion_id, mf.factor_code
                """.formatted(placeholders(suggestionIds.size()));
        return jdbc.query(sql, resultSet -> {
            Map<Long, List<MatchFactorResponse>> rows = new HashMap<>();
            while (resultSet.next()) {
                rows.computeIfAbsent(resultSet.getLong("suggestion_id"), id -> new ArrayList<>())
                        .add(new MatchFactorResponse(
                                resultSet.getString("factor_code"),
                                resultSet.getString("display_name"),
                                resultSet.getBigDecimal("contribution_points"),
                                resultSet.getString("explanation_code"),
                                null));
            }
            return rows;
        }, suggestionIds.toArray());
    }

    /** Suggestions hidden by this user, in one query for a whole page. */
    public Set<Long> dismissedSuggestionIds(long userId, Collection<Long> suggestionIds) {
        if (suggestionIds == null || suggestionIds.isEmpty()) {
            return Set.of();
        }
        List<Object> args = new ArrayList<>();
        args.add(userId);
        args.addAll(suggestionIds);
        String sql = "SELECT suggestion_id FROM match_dismissals WHERE user_id = ? AND suggestion_id IN ("
                + placeholders(suggestionIds.size()) + ")";
        return Set.copyOf(jdbc.queryForList(sql, Long.class, args.toArray()));
    }

    private String placeholders(int count) {
        return String.join(",", Collections.nCopies(count, "?"));
    }

    private MatchSuggestionRow mapSuggestion(java.sql.ResultSet resultSet) throws java.sql.SQLException {
        return new MatchSuggestionRow(
                resultSet.getLong("suggestion_id"),
                resultSet.getLong("lost_report_id"),
                resultSet.getLong("found_report_id"),
                resultSet.getString("algorithm_version"),
                resultSet.getString("source_fingerprint"),
                resultSet.getBoolean("current_snapshot"),
                resultSet.getBigDecimal("score_snapshot"),
                resultSet.getString("review_status"),
                nullableLong(resultSet, "reviewed_by"),
                localDateTime(resultSet.getTimestamp("reviewed_at")),
                localDateTime(resultSet.getTimestamp("created_at")));
    }

    public List<MatchFactorResponse> factors(long suggestionId) {
        return jdbc.query(
                """
                SELECT mf.factor_code, ft.display_name, mf.contribution_points, mf.explanation_code
                FROM match_factors mf
                JOIN match_factor_types ft ON ft.factor_code = mf.factor_code
                WHERE mf.suggestion_id = ?
                ORDER BY mf.factor_code
                """,
                (resultSet, rowNumber) -> new MatchFactorResponse(
                        resultSet.getString("factor_code"),
                        resultSet.getString("display_name"),
                        resultSet.getBigDecimal("contribution_points"),
                        resultSet.getString("explanation_code"),
                        null),
                suggestionId);
    }

    public List<MatchReviewHistoryResponse> reviewHistory(long suggestionId) {
        return jdbc.query(
                """
                SELECT history_id, from_status, to_status, changed_by, reason, changed_at
                FROM match_review_history
                WHERE suggestion_id = ?
                ORDER BY changed_at ASC, history_id ASC
                """,
                (resultSet, rowNumber) -> new MatchReviewHistoryResponse(
                        resultSet.getLong("history_id"),
                        resultSet.getString("from_status"),
                        resultSet.getString("to_status"),
                        resultSet.getLong("changed_by"),
                        resultSet.getString("reason"),
                        localDateTime(resultSet.getTimestamp("changed_at"))),
                suggestionId);
    }

    public List<UserMatchCandidate> listForUser(
            long userId,
            String algorithmVersion,
            BigDecimal minimumScore,
            BigDecimal strongScore,
            String strength,
            int limit,
            long offset) {
        SqlQuery query = userQuery(userId, algorithmVersion, minimumScore, strongScore, strength, false);
        List<Object> args = new ArrayList<>(query.arguments());
        args.add(limit);
        args.add(offset);
        return jdbc.query(
                query.sql()
                        + " ORDER BY ms.score_snapshot DESC, ms.created_at DESC, ms.suggestion_id DESC"
                        + " LIMIT ? OFFSET ?",
                (resultSet, rowNumber) -> new UserMatchCandidate(
                        resultSet.getLong("suggestion_id"),
                        resultSet.getLong("own_report_id"),
                        resultSet.getLong("other_report_id")),
                args.toArray());
    }

    public long countForUser(
            long userId,
            String algorithmVersion,
            BigDecimal minimumScore,
            BigDecimal strongScore,
            String strength) {
        SqlQuery query = userQuery(userId, algorithmVersion, minimumScore, strongScore, strength, true);
        Long count = jdbc.queryForObject(query.sql(), Long.class, query.arguments().toArray());
        return count == null ? 0 : count;
    }

    public List<AdminMatchCandidate> listForAdmin(
            String reviewStatus,
            String algorithmVersion,
            BigDecimal minimumScore,
            BigDecimal strongScore,
            String strength,
            int limit,
            long offset) {
        SqlQuery query = adminQuery(
                reviewStatus, algorithmVersion, minimumScore, strongScore, strength, false);
        List<Object> args = new ArrayList<>(query.arguments());
        args.add(limit);
        args.add(offset);
        return jdbc.query(
                query.sql()
                        + " ORDER BY ms.score_snapshot DESC, ms.created_at DESC, ms.suggestion_id DESC"
                        + " LIMIT ? OFFSET ?",
                (resultSet, rowNumber) -> new AdminMatchCandidate(
                        resultSet.getLong("suggestion_id"),
                        resultSet.getLong("lost_report_id"),
                        resultSet.getString("lost_title"),
                        resultSet.getLong("found_report_id"),
                        resultSet.getString("found_title"),
                        resultSet.getBigDecimal("score_snapshot"),
                        resultSet.getString("review_status"),
                        localDateTime(resultSet.getTimestamp("created_at"))),
                args.toArray());
    }

    public long countForAdmin(
            String reviewStatus,
            String algorithmVersion,
            BigDecimal minimumScore,
            BigDecimal strongScore,
            String strength) {
        SqlQuery query = adminQuery(
                reviewStatus, algorithmVersion, minimumScore, strongScore, strength, true);
        Long count = jdbc.queryForObject(query.sql(), Long.class, query.arguments().toArray());
        return count == null ? 0 : count;
    }

    public boolean confirmOrDismiss(long suggestionId, String status, long reviewerId) {
        return jdbc.update(
                """
                UPDATE match_suggestions
                SET review_status = ?, reviewed_by = ?, reviewed_at = CURRENT_TIMESTAMP(6)
                WHERE suggestion_id = ? AND current_snapshot = TRUE AND review_status = 'PENDING'
                """,
                status,
                reviewerId,
                suggestionId) == 1;
    }

    public void addReviewHistory(long suggestionId, String status, long reviewerId, String reason) {
        jdbc.update(
                """
                INSERT INTO match_review_history
                    (suggestion_id, from_status, to_status, changed_by, reason)
                VALUES (?, 'PENDING', ?, ?, ?)
                """,
                suggestionId,
                status,
                reviewerId,
                reason);
    }

    public void dismissForUser(long suggestionId, long userId) {
        jdbc.update(
                """
                INSERT IGNORE INTO match_dismissals (suggestion_id, user_id)
                VALUES (?, ?)
                """,
                suggestionId,
                userId);
    }

    public boolean isDismissedForUser(long suggestionId, long userId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM match_dismissals WHERE suggestion_id = ? AND user_id = ?",
                Integer.class,
                suggestionId,
                userId);
        return count != null && count > 0;
    }

    public void auditReview(long reviewerId, long suggestionId, String status) {
        jdbc.update(
                """
                INSERT INTO audit_logs (actor_id, action_code, resource_type, resource_id, event_summary)
                VALUES (?, 'MATCH_REVIEWED', 'MATCH_SUGGESTION', ?, ?)
                """,
                reviewerId,
                suggestionId,
                "Match suggestion " + status.toLowerCase(java.util.Locale.ROOT));
    }

    private Optional<Long> findSuggestionId(
            long lostReportId,
            long foundReportId,
            String algorithmVersion,
            String fingerprint) {
        return jdbc.query(
                        """
                        SELECT suggestion_id
                        FROM match_suggestions
                        WHERE lost_report_id = ? AND found_report_id = ?
                          AND algorithm_version = ? AND source_fingerprint = ?
                        """,
                        (resultSet, rowNumber) -> resultSet.getLong("suggestion_id"),
                        lostReportId,
                        foundReportId,
                        algorithmVersion,
                        fingerprint)
                .stream()
                .findFirst();
    }

    private Optional<Long> findCurrentSuggestionId(
            long lostReportId,
            long foundReportId,
            String algorithmVersion) {
        return jdbc.query(
                        """
                        SELECT suggestion_id
                        FROM match_suggestions
                        WHERE lost_report_id = ? AND found_report_id = ?
                          AND algorithm_version = ? AND current_snapshot = TRUE
                        """,
                        (resultSet, rowNumber) -> resultSet.getLong("suggestion_id"),
                        lostReportId,
                        foundReportId,
                        algorithmVersion)
                .stream()
                .findFirst();
    }

    private void insertFactors(long suggestionId, List<RuleBasedMatchScorer.FactorContribution> factors) {
        for (RuleBasedMatchScorer.FactorContribution factor : factors) {
            jdbc.update(
                    """
                    INSERT INTO match_factors
                        (suggestion_id, factor_code, contribution_points, explanation_code)
                    VALUES (?, ?, ?, ?)
                    """,
                    suggestionId,
                    factor.factorCode(),
                    factor.contributionPoints(),
                    factor.explanationCode());
        }
    }

    private SqlQuery userQuery(
            long userId,
            String algorithmVersion,
            BigDecimal minimumScore,
            BigDecimal strongScore,
            String strength,
            boolean count) {
        StringBuilder sql = new StringBuilder(count
                ? "SELECT COUNT(*) "
                : """
                  SELECT ms.suggestion_id,
                         CASE WHEN lost.reporter_id = ? THEN lost.report_id ELSE found.report_id END AS own_report_id,
                         CASE WHEN lost.reporter_id = ? THEN found.report_id ELSE lost.report_id END AS other_report_id
                  """);
        List<Object> args = new ArrayList<>();
        if (!count) {
            args.add(userId);
            args.add(userId);
        }
        sql.append("""
                FROM match_suggestions ms
                JOIN item_reports lost ON lost.report_id = ms.lost_report_id
                JOIN item_reports found ON found.report_id = ms.found_report_id
                JOIN lost_report_details ld ON ld.report_id = lost.report_id
                JOIN found_report_details fd ON fd.report_id = found.report_id
                LEFT JOIN match_dismissals md ON md.suggestion_id = ms.suggestion_id AND md.user_id = ?
                WHERE (lost.reporter_id = ? OR found.reporter_id = ?)
                  AND lost.reporter_id <> found.reporter_id
                  AND md.suggestion_id IS NULL
                  AND ms.current_snapshot = TRUE
                  AND ms.algorithm_version = ?
                  AND ms.review_status IN ('PENDING', 'CONFIRMED')
                  AND ms.score_snapshot >= ?
                  AND lost.publication_status = 'PUBLISHED'
                  AND found.publication_status = 'PUBLISHED'
                  AND (lost.expires_at IS NULL OR lost.expires_at > CURRENT_TIMESTAMP(6))
                  AND (found.expires_at IS NULL OR found.expires_at > CURRENT_TIMESTAMP(6))
                  AND ld.recovery_status = 'OPEN'
                  AND fd.found_item_status = 'AVAILABLE'
                """);
        args.add(userId);
        args.add(userId);
        args.add(userId);
        args.add(algorithmVersion);
        args.add(minimumScore);
        appendStrengthFilter(sql, args, strength, strongScore);
        return new SqlQuery(sql.toString(), args);
    }

    private SqlQuery adminQuery(
            String reviewStatus,
            String algorithmVersion,
            BigDecimal minimumScore,
            BigDecimal strongScore,
            String strength,
            boolean count) {
        StringBuilder sql = new StringBuilder(count
                ? "SELECT COUNT(*) "
                : """
                  SELECT ms.suggestion_id, ms.lost_report_id, lost.title AS lost_title,
                         ms.found_report_id, found.title AS found_title,
                         ms.score_snapshot, ms.review_status, ms.created_at
                  """);
        sql.append("""
                FROM match_suggestions ms
                JOIN item_reports lost ON lost.report_id = ms.lost_report_id
                JOIN item_reports found ON found.report_id = ms.found_report_id
                JOIN lost_report_details ld ON ld.report_id = lost.report_id
                JOIN found_report_details fd ON fd.report_id = found.report_id
                WHERE ms.current_snapshot = TRUE
                  AND ms.algorithm_version = ?
                  AND ms.score_snapshot >= ?
                  AND lost.reporter_id <> found.reporter_id
                  AND lost.publication_status = 'PUBLISHED'
                  AND found.publication_status = 'PUBLISHED'
                  AND (lost.expires_at IS NULL OR lost.expires_at > CURRENT_TIMESTAMP(6))
                  AND (found.expires_at IS NULL OR found.expires_at > CURRENT_TIMESTAMP(6))
                  AND ld.recovery_status = 'OPEN'
                  AND fd.found_item_status = 'AVAILABLE'
                """);
        List<Object> args = new ArrayList<>();
        args.add(algorithmVersion);
        args.add(minimumScore);
        if (reviewStatus != null) {
            sql.append(" AND ms.review_status = ?");
            args.add(reviewStatus);
        }
        appendStrengthFilter(sql, args, strength, strongScore);
        return new SqlQuery(sql.toString(), args);
    }

    private void appendStrengthFilter(
            StringBuilder sql,
            List<Object> args,
            String strength,
            BigDecimal strongScore) {
        if (strength == null) {
            return;
        }
        if ("STRONG".equals(strength)) {
            sql.append(" AND ms.score_snapshot >= ?");
            args.add(strongScore);
        } else {
            sql.append(" AND ms.score_snapshot < ?");
            args.add(strongScore);
        }
    }

    private String matchingReportSelect() {
        return """
                SELECT r.report_id, r.report_kind, r.reporter_id, r.category_id,
                       c.category_code, c.display_name AS category_name, r.title,
                       r.public_description, r.event_location_id, r.event_location_unknown,
                       r.event_location_description, r.occurred_at, r.publication_status,
                       r.expires_at,
                       l.recovery_status, f.found_item_status,
                       COALESCE((
                           SELECT GROUP_CONCAT(
                               CONCAT_WS(':', i.image_origin, i.object_key, i.sha256_hex)
                               ORDER BY i.uploaded_at ASC, i.image_id ASC SEPARATOR ',')
                           FROM item_images i
                           WHERE i.report_id = r.report_id
                             AND i.image_origin = 'USER_UPLOAD'
                       ), '') AS matching_images
                FROM item_reports r
                JOIN categories c ON c.category_id = r.category_id
                LEFT JOIN lost_report_details l ON l.report_id = r.report_id
                LEFT JOIN found_report_details f ON f.report_id = r.report_id
                """;
    }

    private MatchingReport mapReport(java.sql.ResultSet resultSet) throws java.sql.SQLException {
        return new MatchingReport(
                resultSet.getLong("report_id"),
                resultSet.getString("report_kind"),
                resultSet.getLong("reporter_id"),
                resultSet.getLong("category_id"),
                resultSet.getString("category_code"),
                resultSet.getString("category_name"),
                resultSet.getString("title"),
                resultSet.getString("public_description"),
                nullableLong(resultSet, "event_location_id"),
                resultSet.getString("event_location_description"),
                localDateTime(resultSet.getTimestamp("occurred_at")),
                resultSet.getString("publication_status"),
                localDateTime(resultSet.getTimestamp("expires_at")),
                resultSet.getString("recovery_status"),
                resultSet.getString("found_item_status"),
                matchingImages(resultSet.getString("matching_images")),
                resultSet.getBoolean("event_location_unknown"));
    }

    private List<MatchingImage> matchingImages(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        List<MatchingImage> result = new ArrayList<>();
        for (String entry : value.split(",")) {
            String trimmed = entry.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String[] parts = trimmed.split(":", 3);
            if (parts.length != 3 || parts[0].isBlank() || parts[1].isBlank() || parts[2].isBlank()) {
                throw new IllegalStateException("Stored matching image metadata is malformed.");
            }
            ReportImageOrigin origin = ReportImageOrigin.valueOf(parts[0]);
            if (origin == ReportImageOrigin.USER_UPLOAD) {
                result.add(new MatchingImage(parts[1], parts[2], origin));
            }
        }
        return List.copyOf(result);
    }

    private String required(Map<String, String> settings, String key) {
        String value = settings.get(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Required matching setting is missing: " + key);
        }
        return value;
    }

    private java.math.BigDecimal decimal(Map<String, String> settings, String key) {
        return new java.math.BigDecimal(required(settings, key));
    }

    private Long nullableLong(java.sql.ResultSet resultSet, String column) throws java.sql.SQLException {
        long value = resultSet.getLong(column);
        return resultSet.wasNull() ? null : value;
    }

    private LocalDateTime localDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    public record MatchingSettingsRow(
            String algorithmVersion,
            java.math.BigDecimal minimumScore,
            java.math.BigDecimal strongScore,
            java.math.BigDecimal imageWeight,
            java.math.BigDecimal categoryWeight,
            java.math.BigDecimal nameWeight,
            java.math.BigDecimal descriptionWeight,
            java.math.BigDecimal characteristicsWeight,
            java.math.BigDecimal dateWeight,
            java.math.BigDecimal locationWeight) {

        public MatchWeights weights() {
            return new MatchWeights(
                    imageWeight,
                    categoryWeight,
                    nameWeight,
                    descriptionWeight,
                    characteristicsWeight,
                    dateWeight,
                    locationWeight);
        }
    }

    public record MatchSuggestionRow(
            long suggestionId,
            long lostReportId,
            long foundReportId,
            String algorithmVersion,
            String sourceFingerprint,
            boolean currentSnapshot,
            java.math.BigDecimal score,
            String reviewStatus,
            Long reviewedBy,
            LocalDateTime reviewedAt,
            LocalDateTime createdAt) {
    }

    public record Activation(long suggestionId, boolean created) {
    }

    public record UserMatchCandidate(long suggestionId, long ownReportId, long otherReportId) {
    }

    public record AdminMatchCandidate(
            long suggestionId,
            long lostReportId,
            String lostTitle,
            long foundReportId,
            String foundTitle,
            java.math.BigDecimal score,
            String reviewStatus,
            LocalDateTime createdAt) {
    }

    private record SqlQuery(String sql, List<Object> arguments) {
    }
}
