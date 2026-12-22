package edu.university.lostfound.handovers;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class HandoverRepository {

    private final JdbcTemplate jdbc;

    public HandoverRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<ClaimForHandover> lockClaim(long claimId) {
        return jdbc.query(
                        """
                        SELECT c.claim_id, c.found_report_id, c.claimant_id, c.status AS claim_status,
                               r.reporter_id, r.title, r.publication_status, f.found_item_status
                        FROM claims c
                        JOIN item_reports r ON r.report_id = c.found_report_id
                        JOIN found_report_details f ON f.report_id = c.found_report_id
                        WHERE c.claim_id = ?
                        FOR UPDATE
                        """,
                        (resultSet, rowNumber) -> new ClaimForHandover(
                                resultSet.getLong("claim_id"),
                                resultSet.getLong("found_report_id"),
                                resultSet.getLong("claimant_id"),
                                resultSet.getString("claim_status"),
                                resultSet.getLong("reporter_id"),
                                resultSet.getString("title"),
                                resultSet.getString("publication_status"),
                                resultSet.getString("found_item_status")),
                        claimId)
                .stream()
                .findFirst();
    }

    public Optional<HandoverState> lockHandover(long handoverId) {
        return jdbc.query(
                        handoverSelect() + "WHERE h.handover_id = ? FOR UPDATE",
                        (resultSet, rowNumber) -> mapHandoverState(resultSet),
                        handoverId)
                .stream()
                .findFirst();
    }

    public Optional<HandoverState> findHandover(long handoverId) {
        return jdbc.query(
                        handoverSelect() + "WHERE h.handover_id = ?",
                        (resultSet, rowNumber) -> mapHandoverState(resultSet),
                        handoverId)
                .stream()
                .findFirst();
    }

    public long create(
            ClaimForHandover claim,
            long recordedBy,
            LocalDateTime scheduledAt,
            String instructions) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    """
                    INSERT INTO handover_records
                        (found_report_id, claim_id, recorded_by, outcome, scheduled_at, collection_instructions)
                    VALUES (?, ?, ?, 'SCHEDULED', ?, ?)
                    """,
                    Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, claim.foundReportId());
            statement.setLong(2, claim.claimId());
            statement.setLong(3, recordedBy);
            statement.setTimestamp(4, Timestamp.valueOf(scheduledAt));
            statement.setString(5, instructions);
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("The database did not return a handover identifier.");
        }
        return key.longValue();
    }

    public boolean hasScheduledHandover(long foundReportId) {
        Integer count = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM handover_records
                WHERE found_report_id = ? AND outcome = 'SCHEDULED'
                """,
                Integer.class,
                foundReportId);
        return count != null && count > 0;
    }

    public boolean hasCompletedHandover(long foundReportId) {
        Integer count = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM handover_records
                WHERE found_report_id = ? AND outcome = 'COMPLETED'
                """,
                Integer.class,
                foundReportId);
        return count != null && count > 0;
    }

    public boolean changeToCancelled(long handoverId) {
        return jdbc.update(
                """
                UPDATE handover_records
                SET outcome = 'CANCELLED'
                WHERE handover_id = ? AND outcome = 'SCHEDULED'
                """,
                handoverId) == 1;
    }

    public boolean changeToCompleted(
            long handoverId,
            LocalDateTime completedAt,
            String completionNotes) {
        return jdbc.update(
                """
                UPDATE handover_records
                SET outcome = 'COMPLETED', completed_at = ?, completion_notes = ?
                WHERE handover_id = ? AND outcome = 'SCHEDULED'
                """,
                Timestamp.valueOf(completedAt),
                completionNotes,
                handoverId) == 1;
    }

    public boolean changeFoundItemStatus(long reportId, String expected, String next) {
        return jdbc.update(
                """
                UPDATE found_report_details
                SET found_item_status = ?
                WHERE report_id = ? AND found_item_status = ?
                """,
                next,
                reportId,
                expected) == 1;
    }

    public void addItemStateHistory(long reportId, String from, String to, long actorId, String reason) {
        jdbc.update(
                """
                INSERT INTO item_state_history
                    (found_report_id, from_state, to_state, changed_by, reason)
                VALUES (?, ?, ?, ?, ?)
                """,
                reportId,
                from,
                to,
                actorId,
                reason);
    }

    public Long latestArrangementId(long reportId) {
        return jdbc.query(
                        """
                        SELECT arrangement_id
                        FROM custody_events
                        WHERE found_report_id = ?
                        ORDER BY occurred_at DESC, custody_event_id DESC
                        LIMIT 1
                        """,
                        (resultSet, rowNumber) -> resultSet.getLong("arrangement_id"),
                        reportId)
                .stream()
                .findFirst()
                .orElse(null);
    }

    public void recordCollectedCustody(
            long reportId,
            long arrangementId,
            long claimantId,
            long recordedBy,
            String notes,
            LocalDateTime occurredAt) {
        // The collected event replaces the last recorded arrangement/location/custodian.
        PreviousCustodyState previous = jdbc.query(
                """
                SELECT arrangement_id, storage_location_id, custodian_user_id
                FROM custody_events
                WHERE found_report_id = ?
                ORDER BY occurred_at DESC, custody_event_id DESC
                LIMIT 1
                """,
                resultSet -> {
                    if (!resultSet.next()) {
                        return null;
                    }
                    return new PreviousCustodyState(
                            resultSet.getLong("arrangement_id"),
                            resultSet.getObject("storage_location_id", Long.class),
                            resultSet.getObject("custodian_user_id", Long.class));
                },
                reportId);
        Long previousArrangementId = previous == null ? null : previous.arrangementId();
        Long previousStorageLocationId = previous == null ? null : previous.storageLocationId();
        Long previousCustodianUserId = previous == null ? null : previous.custodianUserId();
        jdbc.update(
                """
                INSERT INTO custody_events
                    (found_report_id, arrangement_id, previous_arrangement_id,
                     storage_location_id, previous_storage_location_id,
                     custodian_user_id, previous_custodian_user_id,
                     recorded_by, event_type, notes, occurred_at)
                VALUES (?, ?, ?, NULL, ?, ?, ?, ?, 'COLLECTED', ?, ?)
                """,
                reportId,
                arrangementId,
                previousArrangementId,
                previousStorageLocationId,
                claimantId,
                previousCustodianUserId,
                recordedBy,
                notes,
                Timestamp.valueOf(occurredAt));
    }

    public void addStatusHistory(
            long handoverId,
            String from,
            String to,
            long changedBy,
            String reason) {
        jdbc.update(
                """
                INSERT INTO handover_status_history
                    (handover_id, from_outcome, to_outcome, changed_by, reason)
                VALUES (?, ?, ?, ?, ?)
                """,
                handoverId,
                from,
                to,
                changedBy,
                reason);
    }

    public List<HandoverHistoryResponse> history(long handoverId) {
        return jdbc.query(
                """
                SELECT history_id, from_outcome, to_outcome, changed_by, reason, changed_at
                FROM handover_status_history
                WHERE handover_id = ?
                ORDER BY changed_at ASC, history_id ASC
                """,
                (resultSet, rowNumber) -> new HandoverHistoryResponse(
                        resultSet.getLong("history_id"),
                        resultSet.getString("from_outcome"),
                        resultSet.getString("to_outcome"),
                        resultSet.getLong("changed_by"),
                        resultSet.getString("reason"),
                        localDateTime(resultSet.getTimestamp("changed_at"))),
                handoverId);
    }

    public List<HandoverSummaryResponse> listForClaimant(
            long claimantId,
            String outcome,
            int limit,
            long offset) {
        StringBuilder sql = new StringBuilder("""
                SELECT h.handover_id, h.found_report_id, h.claim_id, r.title, h.outcome,
                       h.scheduled_at, h.completed_at, h.collection_instructions, h.created_at
                FROM handover_records h
                JOIN claims c ON c.claim_id = h.claim_id
                JOIN item_reports r ON r.report_id = h.found_report_id
                WHERE c.claimant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(claimantId);
        if (outcome != null) {
            sql.append(" AND h.outcome = ?");
            args.add(outcome);
        }
        sql.append(" ORDER BY h.created_at DESC, h.handover_id DESC LIMIT ? OFFSET ?");
        args.add(limit);
        args.add(offset);
        return jdbc.query(sql.toString(), (resultSet, rowNumber) -> mapSummary(resultSet), args.toArray());
    }

    public long countForClaimant(long claimantId, String outcome) {
        String sql = """
                SELECT COUNT(*)
                FROM handover_records h
                JOIN claims c ON c.claim_id = h.claim_id
                WHERE c.claimant_id = ?
                """ + (outcome == null ? "" : "AND h.outcome = ?");
        Long count = outcome == null
                ? jdbc.queryForObject(sql, Long.class, claimantId)
                : jdbc.queryForObject(sql, Long.class, claimantId, outcome);
        return count == null ? 0 : count;
    }

    public List<AdminHandoverSummaryResponse> listForAdmin(String outcome, int limit, long offset) {
        StringBuilder sql = new StringBuilder("""
                SELECT h.handover_id, h.found_report_id, r.title, h.claim_id, c.claimant_id,
                       u.display_name, h.outcome, h.scheduled_at, h.completed_at, h.created_at
                FROM handover_records h
                JOIN claims c ON c.claim_id = h.claim_id
                JOIN item_reports r ON r.report_id = h.found_report_id
                JOIN users u ON u.user_id = c.claimant_id
                """);
        List<Object> args = new ArrayList<>();
        if (outcome != null) {
            sql.append(" WHERE h.outcome = ?");
            args.add(outcome);
        }
        sql.append(" ORDER BY h.created_at DESC, h.handover_id DESC LIMIT ? OFFSET ?");
        args.add(limit);
        args.add(offset);
        return jdbc.query(sql.toString(), (resultSet, rowNumber) -> new AdminHandoverSummaryResponse(
                resultSet.getLong("handover_id"),
                resultSet.getLong("found_report_id"),
                resultSet.getString("title"),
                resultSet.getLong("claim_id"),
                resultSet.getLong("claimant_id"),
                resultSet.getString("display_name"),
                resultSet.getString("outcome"),
                localDateTime(resultSet.getTimestamp("scheduled_at")),
                localDateTime(resultSet.getTimestamp("completed_at")),
                localDateTime(resultSet.getTimestamp("created_at"))), args.toArray());
    }

    public long countForAdmin(String outcome) {
        Long count = outcome == null
                ? jdbc.queryForObject("SELECT COUNT(*) FROM handover_records", Long.class)
                : jdbc.queryForObject(
                        "SELECT COUNT(*) FROM handover_records WHERE outcome = ?",
                        Long.class,
                        outcome);
        return count == null ? 0 : count;
    }

    public Optional<HandoverDetailsRow> findDetails(long handoverId) {
        return jdbc.query(
                        handoverSelect() + "WHERE h.handover_id = ?",
                        (resultSet, rowNumber) -> mapHandoverDetails(resultSet),
                        handoverId)
                .stream()
                .findFirst();
    }

    public void audit(long actorId, String action, long handoverId, String summary) {
        jdbc.update(
                """
                INSERT INTO audit_logs (actor_id, action_code, resource_type, resource_id, event_summary)
                VALUES (?, ?, 'HANDOVER', ?, ?)
                """,
                actorId,
                action,
                handoverId,
                summary);
    }

    private String handoverSelect() {
        return """
                SELECT h.handover_id, h.found_report_id, r.title, h.claim_id, c.claimant_id,
                       claimant.display_name AS claimant_display_name, c.status AS claim_status,
                       r.reporter_id, r.publication_status, f.found_item_status,
                       h.outcome, h.scheduled_at, h.completed_at, h.collection_instructions,
                       h.completion_notes, h.recorded_by, h.created_at
                FROM handover_records h
                JOIN claims c ON c.claim_id = h.claim_id
                JOIN item_reports r ON r.report_id = h.found_report_id
                JOIN found_report_details f ON f.report_id = h.found_report_id
                JOIN users claimant ON claimant.user_id = c.claimant_id
                """;
    }

    private HandoverState mapHandoverState(java.sql.ResultSet resultSet)
            throws java.sql.SQLException {
        return new HandoverState(
                resultSet.getLong("handover_id"),
                resultSet.getLong("found_report_id"),
                resultSet.getString("title"),
                resultSet.getLong("claim_id"),
                resultSet.getLong("claimant_id"),
                resultSet.getString("claimant_display_name"),
                resultSet.getString("claim_status"),
                resultSet.getLong("reporter_id"),
                resultSet.getString("publication_status"),
                resultSet.getString("found_item_status"),
                resultSet.getString("outcome"),
                localDateTime(resultSet.getTimestamp("scheduled_at")),
                localDateTime(resultSet.getTimestamp("completed_at")),
                resultSet.getString("collection_instructions"),
                resultSet.getString("completion_notes"),
                resultSet.getLong("recorded_by"),
                localDateTime(resultSet.getTimestamp("created_at")));
    }

    private HandoverDetailsRow mapHandoverDetails(java.sql.ResultSet resultSet)
            throws java.sql.SQLException {
        HandoverState state = mapHandoverState(resultSet);
        return new HandoverDetailsRow(
                state.handoverId(),
                state.foundReportId(),
                state.reportTitle(),
                state.claimId(),
                state.claimantId(),
                state.claimantDisplayName(),
                state.outcome(),
                state.scheduledAt(),
                state.completedAt(),
                state.collectionInstructions(),
                state.completionNotes(),
                state.recordedBy(),
                state.createdAt());
    }

    private HandoverSummaryResponse mapSummary(java.sql.ResultSet resultSet) throws java.sql.SQLException {
        return new HandoverSummaryResponse(
                resultSet.getLong("handover_id"),
                resultSet.getLong("found_report_id"),
                resultSet.getLong("claim_id"),
                resultSet.getString("title"),
                resultSet.getString("outcome"),
                localDateTime(resultSet.getTimestamp("scheduled_at")),
                localDateTime(resultSet.getTimestamp("completed_at")),
                resultSet.getString("collection_instructions"),
                localDateTime(resultSet.getTimestamp("created_at")));
    }

    private LocalDateTime localDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    private record PreviousCustodyState(
            long arrangementId,
            Long storageLocationId,
            Long custodianUserId) {
    }

    public record ClaimForHandover(
            long claimId,
            long foundReportId,
            long claimantId,
            String claimStatus,
            long reportOwnerId,
            String reportTitle,
            String publicationStatus,
            String foundItemStatus) {
    }

    public record HandoverState(
            long handoverId,
            long foundReportId,
            String reportTitle,
            long claimId,
            long claimantId,
            String claimantDisplayName,
            String claimStatus,
            long reportOwnerId,
            String publicationStatus,
            String foundItemStatus,
            String outcome,
            LocalDateTime scheduledAt,
            LocalDateTime completedAt,
            String collectionInstructions,
            String completionNotes,
            long recordedBy,
            LocalDateTime createdAt) {
    }

    public record HandoverDetailsRow(
            long handoverId,
            long foundReportId,
            String reportTitle,
            long claimId,
            long claimantId,
            String claimantDisplayName,
            String outcome,
            LocalDateTime scheduledAt,
            LocalDateTime completedAt,
            String collectionInstructions,
            String completionNotes,
            long recordedBy,
            LocalDateTime createdAt) {
    }
}
