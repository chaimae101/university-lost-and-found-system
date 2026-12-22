package edu.university.lostfound.claims;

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
public class ClaimRepository {

    private final JdbcTemplate jdbc;

    public ClaimRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<FoundReportState> lockFoundReport(long reportId) {
        return jdbc.query(
                        """
                        SELECT r.report_id, r.reporter_id, r.publication_status, r.title,
                               f.found_item_status
                        FROM item_reports r
                        JOIN found_report_details f ON f.report_id = r.report_id
                        WHERE r.report_id = ?
                        FOR UPDATE
                        """,
                        (resultSet, rowNumber) -> new FoundReportState(
                                resultSet.getLong("report_id"),
                                resultSet.getLong("reporter_id"),
                                resultSet.getString("publication_status"),
                                resultSet.getString("found_item_status"),
                                resultSet.getString("title")),
                        reportId)
                .stream()
                .findFirst();
    }

    public Optional<ClaimState> lockClaim(long claimId) {
        return jdbc.query(
                        """
                        SELECT c.claim_id, c.found_report_id, c.claimant_id, c.status,
                               r.reporter_id, r.publication_status, f.found_item_status
                        FROM claims c
                        JOIN item_reports r ON r.report_id = c.found_report_id
                        JOIN found_report_details f ON f.report_id = c.found_report_id
                        WHERE c.claim_id = ?
                        FOR UPDATE
                        """,
                        (resultSet, rowNumber) -> new ClaimState(
                                resultSet.getLong("claim_id"),
                                resultSet.getLong("found_report_id"),
                                resultSet.getLong("claimant_id"),
                                resultSet.getString("status"),
                                resultSet.getLong("reporter_id"),
                                resultSet.getString("publication_status"),
                                resultSet.getString("found_item_status")),
                        claimId)
                .stream()
                .findFirst();
    }

    public Optional<ClaimState> findClaimState(long claimId) {
        return jdbc.query(
                        """
                        SELECT c.claim_id, c.found_report_id, c.claimant_id, c.status,
                               r.reporter_id, r.publication_status, f.found_item_status
                        FROM claims c
                        JOIN item_reports r ON r.report_id = c.found_report_id
                        JOIN found_report_details f ON f.report_id = c.found_report_id
                        WHERE c.claim_id = ?
                        """,
                        (resultSet, rowNumber) -> new ClaimState(
                                resultSet.getLong("claim_id"),
                                resultSet.getLong("found_report_id"),
                                resultSet.getLong("claimant_id"),
                                resultSet.getString("status"),
                                resultSet.getLong("reporter_id"),
                                resultSet.getString("publication_status"),
                                resultSet.getString("found_item_status")),
                        claimId)
                .stream()
                .findFirst();
    }

    public Optional<String> findUserDisplayName(long userId) {
        return jdbc.query(
                        "SELECT display_name FROM users WHERE user_id = ?",
                        (resultSet, rowNumber) -> resultSet.getString("display_name"),
                        userId)
                .stream()
                .findFirst();
    }

    public long createDeclaration(
            long claimId,
            long claimantId,
            String declarationVersion,
            String declarationText,
            String typedSignature) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    """
                    INSERT INTO claim_declarations
                        (claim_id, claimant_id, declaration_version, declaration_text, typed_signature)
                    VALUES (?, ?, ?, ?, ?)
                    """,
                    Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, claimId);
            statement.setLong(2, claimantId);
            statement.setString(3, declarationVersion);
            statement.setString(4, declarationText);
            statement.setString(5, typedSignature);
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("The database did not return a declaration identifier.");
        }
        return key.longValue();
    }

    public Optional<ClaimDeclarationResponse> findDeclaration(long claimId) {
        return jdbc.query(
                        """
                        SELECT d.declaration_id, d.claim_id, d.claimant_id, u.display_name,
                               d.declaration_version, d.declaration_text, d.typed_signature,
                               d.accepted_at
                        FROM claim_declarations d
                        JOIN users u ON u.user_id = d.claimant_id
                        WHERE d.claim_id = ?
                        """,
                        (resultSet, rowNumber) -> new ClaimDeclarationResponse(
                                resultSet.getLong("declaration_id"),
                                resultSet.getLong("claim_id"),
                                resultSet.getLong("claimant_id"),
                                resultSet.getString("display_name"),
                                resultSet.getString("declaration_version"),
                                resultSet.getString("declaration_text"),
                                resultSet.getString("typed_signature"),
                                localDateTime(resultSet.getTimestamp("accepted_at"))),
                        claimId)
                .stream()
                .findFirst();
    }

    public long createClaim(long foundReportId, long claimantId, String privateSubmission) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    """
                    INSERT INTO claims (found_report_id, claimant_id, status, private_submission)
                    VALUES (?, ?, 'PENDING', ?)
                    """,
                    Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, foundReportId);
            statement.setLong(2, claimantId);
            statement.setString(3, privateSubmission);
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("The database did not return a claim identifier.");
        }
        return key.longValue();
    }

    public List<ClaimSummaryResponse> listForClaimant(long claimantId, String status, int limit, long offset) {
        StringBuilder sql = new StringBuilder("""
                SELECT c.claim_id, c.found_report_id, r.title, c.status, c.created_at, c.updated_at
                FROM claims c
                JOIN item_reports r ON r.report_id = c.found_report_id
                WHERE c.claimant_id = ?
                """);
        List<Object> arguments = new ArrayList<>();
        arguments.add(claimantId);
        if (status != null) {
            sql.append(" AND c.status = ?");
            arguments.add(status);
        }
        sql.append(" ORDER BY c.created_at DESC, c.claim_id DESC LIMIT ? OFFSET ?");
        arguments.add(limit);
        arguments.add(offset);
        return jdbc.query(sql.toString(), (resultSet, rowNumber) -> mapSummary(resultSet), arguments.toArray());
    }

    public long countForClaimant(long claimantId, String status) {
        if (status == null) {
            Long count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM claims WHERE claimant_id = ?",
                    Long.class,
                    claimantId);
            return count == null ? 0 : count;
        }
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM claims WHERE claimant_id = ? AND status = ?",
                Long.class,
                claimantId,
                status);
        return count == null ? 0 : count;
    }

    public List<AdminClaimSummaryResponse> listForAdmin(String status, int limit, long offset) {
        StringBuilder sql = new StringBuilder("""
                SELECT c.claim_id, c.found_report_id, r.title, c.claimant_id, u.display_name,
                       c.status, c.created_at, c.updated_at
                FROM claims c
                JOIN item_reports r ON r.report_id = c.found_report_id
                JOIN users u ON u.user_id = c.claimant_id
                """);
        List<Object> arguments = new ArrayList<>();
        if (status != null) {
            sql.append(" WHERE c.status = ?");
            arguments.add(status);
        }
        sql.append(" ORDER BY c.created_at ASC, c.claim_id ASC LIMIT ? OFFSET ?");
        arguments.add(limit);
        arguments.add(offset);
        return jdbc.query(sql.toString(), (resultSet, rowNumber) -> new AdminClaimSummaryResponse(
                resultSet.getLong("claim_id"),
                resultSet.getLong("found_report_id"),
                resultSet.getString("title"),
                resultSet.getLong("claimant_id"),
                resultSet.getString("display_name"),
                resultSet.getString("status"),
                localDateTime(resultSet.getTimestamp("created_at")),
                localDateTime(resultSet.getTimestamp("updated_at"))), arguments.toArray());
    }

    public long countForAdmin(String status) {
        Long count = status == null
                ? jdbc.queryForObject("SELECT COUNT(*) FROM claims", Long.class)
                : jdbc.queryForObject("SELECT COUNT(*) FROM claims WHERE status = ?", Long.class, status);
        return count == null ? 0 : count;
    }

    public Optional<ClaimDetailsRow> findDetails(long claimId) {
        return jdbc.query(
                        """
                        SELECT c.claim_id, c.found_report_id, r.title, c.claimant_id, u.display_name,
                               c.status, c.private_submission, c.created_at, c.updated_at
                        FROM claims c
                        JOIN item_reports r ON r.report_id = c.found_report_id
                        JOIN users u ON u.user_id = c.claimant_id
                        WHERE c.claim_id = ?
                        """,
                        (resultSet, rowNumber) -> new ClaimDetailsRow(
                                resultSet.getLong("claim_id"),
                                resultSet.getLong("found_report_id"),
                                resultSet.getString("title"),
                                resultSet.getLong("claimant_id"),
                                resultSet.getString("display_name"),
                                resultSet.getString("status"),
                                resultSet.getString("private_submission"),
                                localDateTime(resultSet.getTimestamp("created_at")),
                                localDateTime(resultSet.getTimestamp("updated_at"))),
                        claimId)
                .stream()
                .findFirst();
    }

    public List<ClaimStatusHistoryResponse> statusHistory(long claimId) {
        return jdbc.query(
                """
                SELECT history_id, from_status, to_status, changed_by, decision_reason, changed_at
                FROM claim_status_history
                WHERE claim_id = ?
                ORDER BY changed_at ASC, history_id ASC
                """,
                (resultSet, rowNumber) -> new ClaimStatusHistoryResponse(
                        resultSet.getLong("history_id"),
                        resultSet.getString("from_status"),
                        resultSet.getString("to_status"),
                        nullableLong(resultSet.getLong("changed_by"), resultSet.wasNull()),
                        resultSet.getString("decision_reason"),
                        localDateTime(resultSet.getTimestamp("changed_at"))),
                claimId);
    }

    public List<ClaimantResponseEntry> claimantResponses(long claimId) {
        return jdbc.query(
                """
                SELECT response_id, response_text, created_at
                FROM claimant_responses
                WHERE claim_id = ?
                ORDER BY created_at ASC, response_id ASC
                """,
                (resultSet, rowNumber) -> new ClaimantResponseEntry(
                        resultSet.getLong("response_id"),
                        resultSet.getString("response_text"),
                        localDateTime(resultSet.getTimestamp("created_at"))),
                claimId);
    }

    public List<ClaimEvidenceResponse> evidence(long claimId) {
        return jdbc.query(
                """
                SELECT evidence_id, media_type, size_bytes, uploaded_at
                FROM claim_evidence
                WHERE claim_id = ?
                ORDER BY uploaded_at ASC, evidence_id ASC
                """,
                (resultSet, rowNumber) -> new ClaimEvidenceResponse(
                        resultSet.getLong("evidence_id"),
                        resultSet.getString("media_type"),
                        resultSet.getLong("size_bytes"),
                        localDateTime(resultSet.getTimestamp("uploaded_at"))),
                claimId);
    }

    public Optional<StoredClaimEvidence> findEvidence(long claimId, long evidenceId) {
        return jdbc.query(
                        """
                        SELECT evidence_id, claim_id, object_key, media_type, size_bytes
                        FROM claim_evidence
                        WHERE claim_id = ? AND evidence_id = ?
                        """,
                        (resultSet, rowNumber) -> new StoredClaimEvidence(
                                resultSet.getLong("evidence_id"),
                                resultSet.getLong("claim_id"),
                                resultSet.getString("object_key"),
                                resultSet.getString("media_type"),
                                resultSet.getLong("size_bytes")),
                        claimId,
                        evidenceId)
                .stream()
                .findFirst();
    }

    public long evidenceCount(long claimId) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM claim_evidence WHERE claim_id = ?",
                Long.class,
                claimId);
        return count == null ? 0 : count;
    }

    public long createEvidence(
            long claimId,
            long claimantId,
            String objectKey,
            String mediaType,
            long sizeBytes,
            String sha256Hex) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    """
                    INSERT INTO claim_evidence
                        (claim_id, uploaded_by, object_key, media_type, size_bytes, sha256_hex)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """,
                    Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, claimId);
            statement.setLong(2, claimantId);
            statement.setString(3, objectKey);
            statement.setString(4, mediaType);
            statement.setLong(5, sizeBytes);
            statement.setString(6, sha256Hex);
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("The database did not return an evidence identifier.");
        }
        return key.longValue();
    }

    public void addClaimantResponse(long claimId, long claimantId, String responseText) {
        jdbc.update(
                """
                INSERT INTO claimant_responses (claim_id, claimant_id, response_text)
                VALUES (?, ?, ?)
                """,
                claimId,
                claimantId,
                responseText);
    }

    public boolean changeClaimStatus(long claimId, String expectedStatus, String newStatus) {
        return jdbc.update(
                "UPDATE claims SET status = ? WHERE claim_id = ? AND status = ?",
                newStatus,
                claimId,
                expectedStatus) == 1;
    }

    public boolean changeFoundItemStatus(long reportId, String expectedStatus, String newStatus) {
        return jdbc.update(
                """
                UPDATE found_report_details
                SET found_item_status = ?
                WHERE report_id = ? AND found_item_status = ?
                """,
                newStatus,
                reportId,
                expectedStatus) == 1;
    }

    public void recordStatusHistory(
            long claimId,
            String fromStatus,
            String toStatus,
            Long actorId,
            String reason) {
        jdbc.update(
                """
                INSERT INTO claim_status_history
                    (claim_id, from_status, to_status, changed_by, decision_reason)
                VALUES (?, ?, ?, ?, ?)
                """,
                claimId,
                fromStatus,
                toStatus,
                actorId,
                reason);
    }

    public void recordItemStateHistory(
            long reportId,
            String fromStatus,
            String toStatus,
            long actorId,
            String reason) {
        jdbc.update(
                """
                INSERT INTO item_state_history
                    (found_report_id, from_state, to_state, changed_by, reason)
                VALUES (?, ?, ?, ?, ?)
                """,
                reportId,
                fromStatus,
                toStatus,
                actorId,
                reason);
    }

    public void audit(long actorId, String action, long claimId, String summary) {
        jdbc.update(
                """
                INSERT INTO audit_logs (actor_id, action_code, resource_type, resource_id, event_summary)
                VALUES (?, ?, 'CLAIM', ?, ?)
                """,
                actorId,
                action,
                claimId,
                summary);
    }

    private ClaimSummaryResponse mapSummary(java.sql.ResultSet resultSet) throws java.sql.SQLException {
        return new ClaimSummaryResponse(
                resultSet.getLong("claim_id"),
                resultSet.getLong("found_report_id"),
                resultSet.getString("title"),
                resultSet.getString("status"),
                localDateTime(resultSet.getTimestamp("created_at")),
                localDateTime(resultSet.getTimestamp("updated_at")));
    }

    private Long nullableLong(long value, boolean wasNull) {
        return wasNull ? null : value;
    }

    private LocalDateTime localDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    public record FoundReportState(
            long reportId,
            long reporterId,
            String publicationStatus,
            String foundItemStatus,
            String title) {
    }

    public record ClaimState(
            long claimId,
            long foundReportId,
            long claimantId,
            String status,
            long reportOwnerId,
            String publicationStatus,
            String foundItemStatus) {
    }

    public record ClaimDetailsRow(
            long claimId,
            long foundReportId,
            String reportTitle,
            long claimantId,
            String claimantDisplayName,
            String status,
            String privateSubmission,
            LocalDateTime createdAt,
            LocalDateTime updatedAt) {
    }

    public record StoredClaimEvidence(
            long evidenceId,
            long claimId,
            String objectKey,
            String mediaType,
            long sizeBytes) {
    }
}
