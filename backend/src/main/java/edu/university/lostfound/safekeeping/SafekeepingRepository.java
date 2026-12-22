package edu.university.lostfound.safekeeping;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SafekeepingRepository {

    private final JdbcTemplate jdbc;

    public SafekeepingRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<FoundItemState> lockFoundItem(long reportId) {
        return jdbc.query(
                        """
                        SELECT r.report_id, r.reporter_id, r.title, r.publication_status,
                               f.found_item_status
                        FROM item_reports r
                        JOIN found_report_details f ON f.report_id = r.report_id
                        WHERE r.report_id = ?
                        FOR UPDATE
                        """,
                        (resultSet, rowNumber) -> new FoundItemState(
                                resultSet.getLong("report_id"),
                                resultSet.getLong("reporter_id"),
                                resultSet.getString("title"),
                                resultSet.getString("publication_status"),
                                resultSet.getString("found_item_status")),
                        reportId)
                .stream()
                .findFirst();
    }

    public Optional<FoundItemState> findFoundItem(long reportId) {
        return jdbc.query(
                        """
                        SELECT r.report_id, r.reporter_id, r.title, r.publication_status,
                               f.found_item_status
                        FROM item_reports r
                        JOIN found_report_details f ON f.report_id = r.report_id
                        WHERE r.report_id = ?
                        """,
                        (resultSet, rowNumber) -> new FoundItemState(
                                resultSet.getLong("report_id"),
                                resultSet.getLong("reporter_id"),
                                resultSet.getString("title"),
                                resultSet.getString("publication_status"),
                                resultSet.getString("found_item_status")),
                        reportId)
                .stream()
                .findFirst();
    }

    public Optional<ArrangementPolicy> findArrangement(String code) {
        return jdbc.query(
                        """
                        SELECT arrangement_id, arrangement_code, display_name, requires_custodian,
                               reporter_may_be_custodian, requires_storage_location
                        FROM storage_arrangements
                        WHERE arrangement_code = ? AND active = TRUE
                        """,
                        (resultSet, rowNumber) -> new ArrangementPolicy(
                                resultSet.getLong("arrangement_id"),
                                resultSet.getString("arrangement_code"),
                                resultSet.getString("display_name"),
                                resultSet.getBoolean("requires_custodian"),
                                resultSet.getBoolean("reporter_may_be_custodian"),
                                resultSet.getBoolean("requires_storage_location")),
                        code)
                .stream()
                .findFirst();
    }

    public boolean isActiveStorageLocation(long storageLocationId) {
        Integer matches = jdbc.queryForObject(
                "SELECT COUNT(*) FROM storage_locations WHERE storage_location_id = ? AND active = TRUE",
                Integer.class,
                storageLocationId);
        return matches != null && matches > 0;
    }

    public boolean isActiveUser(long userId) {
        Integer matches = jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE user_id = ? AND account_status = 'ACTIVE'",
                Integer.class,
                userId);
        return matches != null && matches > 0;
    }

    public boolean hasStaffOrAdminRole(long userId) {
        Integer matches = jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM user_roles ur
                JOIN roles r ON r.role_id = ur.role_id
                WHERE ur.user_id = ? AND r.role_code IN ('STAFF', 'ADMIN')
                """,
                Integer.class,
                userId);
        return matches != null && matches > 0;
    }

    public boolean hasActiveClaim(long reportId) {
        Integer matches = jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM claims
                WHERE found_report_id = ?
                  AND status IN ('PENDING', 'UNDER_REVIEW', 'ADDITIONAL_INFO_REQUESTED', 'APPROVED')
                """,
                Integer.class,
                reportId);
        return matches != null && matches > 0;
    }

    public Optional<CustodyEventResponse> currentCustody(long reportId) {
        return jdbc.query(
                        custodySelect()
                                + """
                                  WHERE ce.found_report_id = ?
                                  ORDER BY ce.occurred_at DESC, ce.custody_event_id DESC
                                  LIMIT 1
                                  """,
                        (resultSet, rowNumber) -> mapCustodyEvent(resultSet),
                        reportId)
                .stream()
                .findFirst();
    }

    public List<CustodyEventResponse> custodyHistory(long reportId) {
        return jdbc.query(
                custodySelect()
                        + """
                          WHERE ce.found_report_id = ?
                          ORDER BY ce.occurred_at ASC, ce.custody_event_id ASC
                          """,
                (resultSet, rowNumber) -> mapCustodyEvent(resultSet),
                reportId);
    }

    public List<ItemStateHistoryResponse> availabilityHistory(long reportId) {
        return jdbc.query(
                """
                SELECT history_id, from_state, to_state, changed_by, reason, changed_at
                FROM item_state_history
                WHERE found_report_id = ?
                ORDER BY changed_at ASC, history_id ASC
                """,
                (resultSet, rowNumber) -> new ItemStateHistoryResponse(
                        resultSet.getLong("history_id"),
                        resultSet.getString("from_state"),
                        resultSet.getString("to_state"),
                        nullableLong(resultSet, "changed_by"),
                        resultSet.getString("reason"),
                        localDateTime(resultSet.getTimestamp("changed_at"))),
                reportId);
    }

    public void addCustodyEvent(
            long reportId,
            ArrangementPolicy arrangement,
            Long previousArrangementId,
            Long previousStorageLocationId,
            Long previousCustodianUserId,
            Long storageLocationId,
            Long custodianUserId,
            long recordedBy,
            String eventType,
            String notes,
            LocalDateTime occurredAt) {
        jdbc.update(
                """
                INSERT INTO custody_events
                    (found_report_id, arrangement_id, previous_arrangement_id,
                     storage_location_id, previous_storage_location_id,
                     custodian_user_id, previous_custodian_user_id,
                     recorded_by, event_type, notes, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                reportId,
                arrangement.arrangementId(),
                previousArrangementId,
                storageLocationId,
                previousStorageLocationId,
                custodianUserId,
                previousCustodianUserId,
                recordedBy,
                eventType,
                notes,
                Timestamp.valueOf(occurredAt));
    }

    public boolean changeAvailability(long reportId, String expected, String next) {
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

    public void recordAvailabilityChange(
            long reportId,
            String from,
            String to,
            long actorId,
            String reason) {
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

    public void audit(long actorId, String action, long reportId, String summary) {
        jdbc.update(
                """
                INSERT INTO audit_logs (actor_id, action_code, resource_type, resource_id, event_summary)
                VALUES (?, ?, 'SAFEKEEPING', ?, ?)
                """,
                actorId,
                action,
                reportId,
                summary);
    }

    private String custodySelect() {
        return """
                SELECT ce.custody_event_id, ce.event_type, ce.arrangement_id,
                       sa.arrangement_code, sa.display_name AS arrangement_name,
                       ce.storage_location_id, sl.location_code AS storage_location_code,
                       sl.display_name AS storage_location_name, ce.custodian_user_id,
                       custodian.display_name AS custodian_display_name, ce.recorded_by,
                       recorder.display_name AS recorded_by_name,
                       ce.previous_arrangement_id, psa.arrangement_code AS previous_arrangement_code,
                       psa.display_name AS previous_arrangement_name,
                       ce.previous_storage_location_id, psl.location_code AS previous_storage_location_code,
                       psl.display_name AS previous_storage_location_name,
                       ce.previous_custodian_user_id,
                       pcustodian.display_name AS previous_custodian_display_name,
                       ce.notes, ce.occurred_at, ce.recorded_at
                FROM custody_events ce
                JOIN storage_arrangements sa ON sa.arrangement_id = ce.arrangement_id
                LEFT JOIN storage_locations sl ON sl.storage_location_id = ce.storage_location_id
                LEFT JOIN users custodian ON custodian.user_id = ce.custodian_user_id
                LEFT JOIN users recorder ON recorder.user_id = ce.recorded_by
                LEFT JOIN storage_arrangements psa ON psa.arrangement_id = ce.previous_arrangement_id
                LEFT JOIN storage_locations psl ON psl.storage_location_id = ce.previous_storage_location_id
                LEFT JOIN users pcustodian ON pcustodian.user_id = ce.previous_custodian_user_id
                """;
    }

    private CustodyEventResponse mapCustodyEvent(java.sql.ResultSet resultSet)
            throws java.sql.SQLException {
        return new CustodyEventResponse(
                resultSet.getLong("custody_event_id"),
                resultSet.getString("event_type"),
                resultSet.getString("arrangement_code"),
                resultSet.getString("arrangement_name"),
                nullableLong(resultSet, "storage_location_id"),
                resultSet.getString("storage_location_code"),
                resultSet.getString("storage_location_name"),
                nullableLong(resultSet, "custodian_user_id"),
                resultSet.getString("custodian_display_name"),
                resultSet.getLong("recorded_by"),
                resultSet.getString("notes"),
                localDateTime(resultSet.getTimestamp("occurred_at")),
                localDateTime(resultSet.getTimestamp("recorded_at")),
                resultSet.getLong("arrangement_id"),
                nullableLong(resultSet, "previous_arrangement_id"),
                resultSet.getString("previous_arrangement_code"),
                resultSet.getString("previous_arrangement_name"),
                nullableLong(resultSet, "previous_storage_location_id"),
                resultSet.getString("previous_storage_location_code"),
                resultSet.getString("previous_storage_location_name"),
                nullableLong(resultSet, "previous_custodian_user_id"),
                resultSet.getString("previous_custodian_display_name"),
                resultSet.getString("recorded_by_name"));
    }

    private Long nullableLong(java.sql.ResultSet resultSet, String column) throws java.sql.SQLException {
        long value = resultSet.getLong(column);
        return resultSet.wasNull() ? null : value;
    }

    private LocalDateTime localDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    public record FoundItemState(
            long reportId,
            long reporterId,
            String title,
            String publicationStatus,
            String foundItemStatus) {
    }

    public record ArrangementPolicy(
            long arrangementId,
            String code,
            String displayName,
            boolean requiresCustodian,
            boolean reporterMayBeCustodian,
            boolean requiresStorageLocation) {
    }
}
