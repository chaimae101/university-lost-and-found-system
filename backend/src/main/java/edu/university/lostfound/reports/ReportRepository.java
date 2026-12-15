package edu.university.lostfound.reports;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class ReportRepository {

    private static final String PUBLIC_SELECT = """
            SELECT r.report_id, r.report_kind, c.category_code, c.display_name AS category_name,
                   r.title, r.public_description, r.occurred_at, r.event_location_description,
                   r.publication_status, f.found_item_status, l.recovery_status,
                   COALESCE(f.is_valuable, FALSE) AS is_valuable
            FROM item_reports r
            JOIN categories c ON c.category_id = r.category_id
            LEFT JOIN lost_report_details l ON l.report_id = r.report_id
            LEFT JOIN found_report_details f ON f.report_id = r.report_id
            """;

    private static final java.util.Set<String> SEARCH_STOP_WORDS = java.util.Set.of(
            "a", "an", "and", "at", "for", "from", "in", "of", "on", "or", "the", "to", "with");

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate namedJdbc;

    public ReportRepository(JdbcTemplate jdbc, NamedParameterJdbcTemplate namedJdbc) {
        this.jdbc = jdbc;
        this.namedJdbc = namedJdbc;
    }

    public long createReport(
            String kind,
            long reporterId,
            String title,
            String description,
            long categoryId,
            Long eventLocationId,
            String eventLocationDescription,
            LocalDateTime occurredAt) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    """
                    INSERT INTO item_reports
                        (report_kind, reporter_id, category_id, event_location_id,
                         event_location_description, title, public_description,
                         occurred_at, publication_status)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'SUBMITTED')
                    """,
                    Statement.RETURN_GENERATED_KEYS);
            statement.setString(1, kind);
            statement.setLong(2, reporterId);
            statement.setLong(3, categoryId);
            if (eventLocationId == null) {
                statement.setNull(4, java.sql.Types.BIGINT);
            } else {
                statement.setLong(4, eventLocationId);
            }
            statement.setString(5, eventLocationDescription);
            statement.setString(6, title);
            statement.setString(7, description);
            statement.setTimestamp(8, Timestamp.valueOf(occurredAt));
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("The database did not return a report identifier.");
        }
        return key.longValue();
    }

    public void createLostDetails(long reportId, String privateIdentifiers) {
        jdbc.update(
                """
                INSERT INTO lost_report_details (report_id, recovery_status, private_identifiers)
                VALUES (?, 'OPEN', ?)
                """,
                reportId,
                privateIdentifiers);
    }

    public void createFoundDetails(long reportId, String itemStatus, String privateIdentifiers) {
        createFoundDetails(reportId, itemStatus, privateIdentifiers, false);
    }

    public void createFoundDetails(
            long reportId,
            String itemStatus,
            String privateIdentifiers,
            boolean valuable) {
        jdbc.update(
                """
                INSERT INTO found_report_details
                    (report_id, found_item_status, private_identifiers, is_valuable)
                VALUES (?, ?, ?, ?)
                """,
                reportId,
                itemStatus,
                privateIdentifiers,
                valuable);
    }

    public Optional<StorageArrangementPolicy> findStorageArrangement(String code) {
        return jdbc.query(
                        """
                        SELECT arrangement_id, arrangement_code, requires_custodian,
                               reporter_may_be_custodian, requires_storage_location
                        FROM storage_arrangements
                        WHERE arrangement_code = ? AND active = TRUE
                        """,
                        (resultSet, rowNumber) -> new StorageArrangementPolicy(
                                resultSet.getLong("arrangement_id"),
                                resultSet.getString("arrangement_code"),
                                resultSet.getBoolean("requires_custodian"),
                                resultSet.getBoolean("reporter_may_be_custodian"),
                                resultSet.getBoolean("requires_storage_location")),
                        code)
                .stream()
                .findFirst();
    }

    public boolean categoryExists(long categoryId) {
        Integer matches = jdbc.queryForObject(
                "SELECT COUNT(*) FROM categories WHERE category_id = ? AND active = TRUE",
                Integer.class,
                categoryId);
        return matches != null && matches > 0;
    }

    public boolean campusLocationExists(long locationId) {
        Integer matches = jdbc.queryForObject(
                "SELECT COUNT(*) FROM campus_locations WHERE location_id = ? AND active = TRUE",
                Integer.class,
                locationId);
        return matches != null && matches > 0;
    }

    public boolean isActiveStorageLocation(long storageLocationId) {
        Integer matches = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM storage_locations
                WHERE storage_location_id = ? AND active = TRUE
                """,
                Integer.class,
                storageLocationId);
        return matches != null && matches > 0;
    }

    public void createReportStatusHistory(
            long reportId,
            String fromStatus,
            String toStatus,
            Long actorId,
            String reason) {
        jdbc.update(
                """
                INSERT INTO report_status_history
                    (report_id, from_status, to_status, changed_by, reason)
                VALUES (?, ?, ?, ?, ?)
                """,
                reportId,
                fromStatus,
                toStatus,
                actorId,
                reason);
    }

    public void createItemStateHistory(
            long reportId,
            String fromState,
            String toState,
            Long actorId,
            String reason) {
        jdbc.update(
                """
                INSERT INTO item_state_history
                    (found_report_id, from_state, to_state, changed_by, reason)
                VALUES (?, ?, ?, ?, ?)
                """,
                reportId,
                fromState,
                toState,
                actorId,
                reason);
    }

    public void createLostRecoveryHistory(
            long reportId,
            String fromStatus,
            String toStatus,
            Long actorId,
            String reason) {
        jdbc.update(
                """
                INSERT INTO lost_recovery_history
                    (lost_report_id, from_status, to_status, changed_by, reason)
                VALUES (?, ?, ?, ?, ?)
                """,
                reportId,
                fromStatus,
                toStatus,
                actorId,
                reason);
    }

    public void createCustodyEvent(
            long reportId,
            long arrangementId,
            Long storageLocationId,
            Long custodianId,
            long actorId,
            String eventType,
            String notes,
            LocalDateTime occurredAt) {
        jdbc.update(
                """
                INSERT INTO custody_events
                    (found_report_id, arrangement_id, storage_location_id, custodian_user_id,
                     recorded_by, event_type, notes, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                reportId,
                arrangementId,
                storageLocationId,
                custodianId,
                actorId,
                eventType,
                notes,
                Timestamp.valueOf(occurredAt));
    }

    public Optional<OwnedReportResponse> findOwnedReport(long reportId, long ownerId) {
        return jdbc.query(
                        """
                        SELECT r.report_id, r.report_kind, r.category_id, r.title,
                               r.public_description, r.occurred_at, r.event_location_id,
                               r.event_location_description, r.publication_status,
                               l.private_identifiers AS lost_private_identifiers,
                               l.recovery_status,
                               f.private_identifiers AS found_private_identifiers,
                               f.found_item_status,
                               COALESCE(f.is_valuable, FALSE) AS is_valuable,
                               (
                                   SELECT sa.arrangement_code
                                   FROM custody_events ce
                                   JOIN storage_arrangements sa ON sa.arrangement_id = ce.arrangement_id
                                   WHERE ce.found_report_id = r.report_id
                                   ORDER BY ce.occurred_at DESC, ce.custody_event_id DESC
                                   LIMIT 1
                               ) AS storage_arrangement_code
                        FROM item_reports r
                        LEFT JOIN lost_report_details l ON l.report_id = r.report_id
                        LEFT JOIN found_report_details f ON f.report_id = r.report_id
                        WHERE r.report_id = ? AND r.reporter_id = ?
                        """,
                        (resultSet, rowNumber) -> {
                            String kind = resultSet.getString("report_kind");
                            String privateIdentifiers = "LOST".equals(kind)
                                    ? resultSet.getString("lost_private_identifiers")
                                    : resultSet.getString("found_private_identifiers");
                            return new OwnedReportResponse(
                                    resultSet.getLong("report_id"),
                                    kind,
                                    resultSet.getLong("category_id"),
                                    resultSet.getString("title"),
                                    resultSet.getString("public_description"),
                                    nullableDateTime(resultSet, "occurred_at"),
                                    nullableLong(resultSet, "event_location_id"),
                                    resultSet.getString("event_location_description"),
                                    resultSet.getString("publication_status"),
                                    privateIdentifiers,
                                    resultSet.getString("recovery_status"),
                                    resultSet.getString("found_item_status"),
                                    resultSet.getString("storage_arrangement_code"),
                                    resultSet.getBoolean("is_valuable"),
                                    imagesForReport(resultSet.getLong("report_id")));
                        },
                        reportId,
                        ownerId)
                .stream()
                .findFirst();
    }

    public Optional<OwnedReportResponse> findReportForModerator(long reportId) {
        return jdbc.query(
                        """
                        SELECT r.report_id, r.report_kind, r.category_id, r.title,
                               r.public_description, r.occurred_at, r.event_location_id,
                               r.event_location_description, r.publication_status,
                               l.private_identifiers AS lost_private_identifiers,
                               l.recovery_status,
                               f.private_identifiers AS found_private_identifiers,
                               f.found_item_status,
                               COALESCE(f.is_valuable, FALSE) AS is_valuable,
                               (
                                   SELECT sa.arrangement_code
                                   FROM custody_events ce
                                   JOIN storage_arrangements sa ON sa.arrangement_id = ce.arrangement_id
                                   WHERE ce.found_report_id = r.report_id
                                   ORDER BY ce.occurred_at DESC, ce.custody_event_id DESC
                                   LIMIT 1
                               ) AS storage_arrangement_code
                        FROM item_reports r
                        LEFT JOIN lost_report_details l ON l.report_id = r.report_id
                        LEFT JOIN found_report_details f ON f.report_id = r.report_id
                        WHERE r.report_id = ?
                        """,
                        (resultSet, rowNumber) -> {
                            String kind = resultSet.getString("report_kind");
                            String privateIdentifiers = "LOST".equals(kind)
                                    ? resultSet.getString("lost_private_identifiers")
                                    : resultSet.getString("found_private_identifiers");
                            return new OwnedReportResponse(
                                    resultSet.getLong("report_id"),
                                    kind,
                                    resultSet.getLong("category_id"),
                                    resultSet.getString("title"),
                                    resultSet.getString("public_description"),
                                    nullableDateTime(resultSet, "occurred_at"),
                                    nullableLong(resultSet, "event_location_id"),
                                    resultSet.getString("event_location_description"),
                                    resultSet.getString("publication_status"),
                                    privateIdentifiers,
                                    resultSet.getString("recovery_status"),
                                    resultSet.getString("found_item_status"),
                                    resultSet.getString("storage_arrangement_code"),
                                    resultSet.getBoolean("is_valuable"),
                                    imagesForReport(resultSet.getLong("report_id")));
                        },
                        reportId)
                .stream()
                .findFirst();
    }

    public List<OwnedReportResponse> listOwnedReports(long ownerId, String kind, String status, int limit, long offset) {
        StringBuilder sql = new StringBuilder("""
                SELECT r.report_id, r.report_kind, r.category_id, r.title,
                       r.public_description, r.occurred_at, r.event_location_id,
                       r.event_location_description, r.publication_status,
                       l.private_identifiers AS lost_private_identifiers,
                       l.recovery_status,
                       f.private_identifiers AS found_private_identifiers,
                       f.found_item_status,
                       COALESCE(f.is_valuable, FALSE) AS is_valuable,
                       (
                           SELECT sa.arrangement_code
                           FROM custody_events ce
                           JOIN storage_arrangements sa ON sa.arrangement_id = ce.arrangement_id
                           WHERE ce.found_report_id = r.report_id
                           ORDER BY ce.occurred_at DESC, ce.custody_event_id DESC
                           LIMIT 1
                       ) AS storage_arrangement_code
                FROM item_reports r
                LEFT JOIN lost_report_details l ON l.report_id = r.report_id
                LEFT JOIN found_report_details f ON f.report_id = r.report_id
                WHERE r.reporter_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(ownerId);
        if (kind != null) {
            sql.append(" AND r.report_kind = ?");
            args.add(kind);
        }
        if (status != null) {
            sql.append(" AND r.publication_status = ?");
            args.add(status);
        }
        sql.append(" ORDER BY r.created_at DESC, r.report_id DESC LIMIT ? OFFSET ?");
        args.add(limit);
        args.add(offset);
        return jdbc.query(sql.toString(), (resultSet, rowNumber) -> {
            String reportKind = resultSet.getString("report_kind");
            String privateIdentifiers = "LOST".equals(reportKind)
                    ? resultSet.getString("lost_private_identifiers")
                    : resultSet.getString("found_private_identifiers");
            return new OwnedReportResponse(
                    resultSet.getLong("report_id"),
                    reportKind,
                    resultSet.getLong("category_id"),
                    resultSet.getString("title"),
                    resultSet.getString("public_description"),
                    nullableDateTime(resultSet, "occurred_at"),
                    nullableLong(resultSet, "event_location_id"),
                    resultSet.getString("event_location_description"),
                    resultSet.getString("publication_status"),
                    privateIdentifiers,
                    resultSet.getString("recovery_status"),
                    resultSet.getString("found_item_status"),
                    resultSet.getString("storage_arrangement_code"),
                    resultSet.getBoolean("is_valuable"),
                    imagesForReport(resultSet.getLong("report_id")));
        }, args.toArray());
    }

    public ReportPage<PublicItemResponse> searchPublic(PublicSearchFilter filter) {
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("kind", filter.kind())
                .addValue("categoryId", filter.categoryId())
                .addValue("locationId", filter.locationId())
                .addValue("locationKeyword", filter.locationKeyword() == null
                        ? null
                        : "%" + filter.locationKeyword() + "%")
                .addValue("from", filter.from())
                .addValue("to", filter.to());
        StringBuilder filters = new StringBuilder("""
                WHERE r.publication_status = 'PUBLISHED'
                  AND (r.expires_at IS NULL OR r.expires_at > CURRENT_TIMESTAMP(6))
                  AND (r.report_kind <> 'LOST' OR l.recovery_status = 'OPEN')
                  AND (:kind IS NULL OR r.report_kind = :kind)
                  AND (:categoryId IS NULL OR r.category_id = :categoryId)
                  AND (:locationId IS NULL OR r.event_location_id = :locationId)
                  AND (:locationKeyword IS NULL OR r.event_location_description LIKE :locationKeyword)
                  AND (:from IS NULL OR r.occurred_at >= :from)
                  AND (:to IS NULL OR r.occurred_at <= :to)
                """);
        appendKeywordFilters(filters, parameters, filter.keyword());

        Long total = namedJdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM item_reports r
                LEFT JOIN lost_report_details l ON l.report_id = r.report_id
                """ + filters,
                parameters,
                Long.class);

        String sortColumn = switch (filter.sort()) {
            case "title" -> "r.title";
            case "occurredAt" -> "r.occurred_at";
            default -> "r.created_at";
        };
        String direction = "ASC".equalsIgnoreCase(filter.direction()) ? "ASC" : "DESC";
        parameters.addValue("limit", filter.size())
                .addValue("offset", (long) filter.page() * filter.size());
        String dataSql = PUBLIC_SELECT + filters
                + " ORDER BY " + sortColumn + " " + direction + ", r.report_id DESC"
                + " LIMIT :limit OFFSET :offset";
        List<PublicItemResponse> items = namedJdbc.query(dataSql, parameters, (resultSet, rowNumber) ->
                new PublicItemResponse(
                        resultSet.getLong("report_id"),
                        resultSet.getString("report_kind"),
                        resultSet.getString("category_code"),
                        resultSet.getString("category_name"),
                        resultSet.getString("title"),
                        resultSet.getString("public_description"),
                        nullableDateTime(resultSet, "occurred_at"),
                        resultSet.getString("event_location_description"),
                        resultSet.getString("publication_status"),
                        resultSet.getString("found_item_status"),
                        resultSet.getString("recovery_status"),
                        resultSet.getBoolean("is_valuable"),
                        imagesForReport(resultSet.getLong("report_id"))));
        long totalItems = total == null ? 0 : total;
        int totalPages = (int) ((totalItems + filter.size() - 1) / filter.size());
        return new ReportPage<>(items, filter.page(), filter.size(), totalItems, totalPages);
    }

    private void appendKeywordFilters(
            StringBuilder filters,
            MapSqlParameterSource parameters,
            String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return;
        }
        String normalized = keyword.toLowerCase(java.util.Locale.ROOT);
        List<String> tokens = new ArrayList<>();
        for (String token : normalized.split("[^\\p{L}\\p{N}]+")) {
            if (token.length() > 1
                    && !SEARCH_STOP_WORDS.contains(token)
                    && !tokens.contains(token)) {
                tokens.add(token);
            }
        }
        for (int index = 0; index < tokens.size(); index++) {
            String token = tokens.get(index);
            List<String> prefixes = searchPrefixes(token);
            filters.append(" AND (");
            for (int prefixIndex = 0; prefixIndex < prefixes.size(); prefixIndex++) {
                String parameterName = "keyword" + index + "_" + prefixIndex;
                parameters.addValue(parameterName, "%" + prefixes.get(prefixIndex) + "%");
                if (prefixIndex > 0) {
                    filters.append(" OR ");
                }
                filters.append("(r.title LIKE :").append(parameterName)
                        .append(" OR r.public_description LIKE :").append(parameterName)
                        .append(" OR r.event_location_description LIKE :").append(parameterName)
                        .append(")");
            }
            filters.append(")");
        }
    }

    private List<String> searchPrefixes(String token) {
        List<String> prefixes = new ArrayList<>();
        prefixes.add(token);
        if (token.length() > 5 && token.endsWith("ing")) {
            prefixes.add(token.substring(0, token.length() - 3));
        }
        if (token.length() > 4 && token.endsWith("ies")) {
            prefixes.add(token.substring(0, token.length() - 3) + "y");
        }
        if (token.length() > 4 && token.endsWith("es")) {
            prefixes.add(token.substring(0, token.length() - 2));
        }
        if (token.length() > 3 && token.endsWith("s")) {
            prefixes.add(token.substring(0, token.length() - 1));
        }
        if (token.startsWith("handwrit")) {
            prefixes.add("handwrit");
        }
        return prefixes.stream().distinct().toList();
    }

    public Optional<PublicItemResponse> findPublicReport(long reportId) {
        return jdbc.query(
                PUBLIC_SELECT + """
                        WHERE r.report_id = ?
                          AND r.publication_status = 'PUBLISHED'
                          AND (r.expires_at IS NULL OR r.expires_at > CURRENT_TIMESTAMP(6))
                          AND (r.report_kind <> 'LOST' OR EXISTS (
                              SELECT 1 FROM lost_report_details l
                              WHERE l.report_id = r.report_id AND l.recovery_status = 'OPEN'
                          ))
                        """,
                        (resultSet, rowNumber) -> new PublicItemResponse(
                                resultSet.getLong("report_id"),
                                resultSet.getString("report_kind"),
                                resultSet.getString("category_code"),
                                resultSet.getString("category_name"),
                                resultSet.getString("title"),
                                resultSet.getString("public_description"),
                                nullableDateTime(resultSet, "occurred_at"),
                                resultSet.getString("event_location_description"),
                                resultSet.getString("publication_status"),
                                resultSet.getString("found_item_status"),
                                resultSet.getString("recovery_status"),
                                resultSet.getBoolean("is_valuable"),
                                imagesForReport(resultSet.getLong("report_id"))),
                        reportId)
                .stream()
                .findFirst();
    }

    public long countOwnedReports(long ownerId, String kind, String status) {
        StringBuilder sql = new StringBuilder(
                "SELECT COUNT(*) FROM item_reports WHERE reporter_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(ownerId);
        if (kind != null) {
            sql.append(" AND report_kind = ?");
            args.add(kind);
        }
        if (status != null) {
            sql.append(" AND publication_status = ?");
            args.add(status);
        }
        Long count = jdbc.queryForObject(sql.toString(), Long.class, args.toArray());
        return count == null ? 0 : count;
    }

    public ReportPage<PublicItemResponse> listForModeration(
            String kind,
            String status,
            int page,
            int size) {
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("kind", kind)
                .addValue("status", status)
                .addValue("limit", size)
                .addValue("offset", (long) page * size);
        String filters = """
                WHERE (:kind IS NULL OR r.report_kind = :kind)
                  AND (:status IS NULL OR r.publication_status = :status)
                """;
        Long total = namedJdbc.queryForObject(
                "SELECT COUNT(*) FROM item_reports r " + filters,
                parameters,
                Long.class);
        List<PublicItemResponse> content = namedJdbc.query(
                PUBLIC_SELECT + filters + " ORDER BY r.created_at ASC, r.report_id ASC LIMIT :limit OFFSET :offset",
                parameters,
                (resultSet, rowNumber) -> new PublicItemResponse(
                        resultSet.getLong("report_id"),
                        resultSet.getString("report_kind"),
                        resultSet.getString("category_code"),
                        resultSet.getString("category_name"),
                        resultSet.getString("title"),
                        resultSet.getString("public_description"),
                        nullableDateTime(resultSet, "occurred_at"),
                        resultSet.getString("event_location_description"),
                        resultSet.getString("publication_status"),
                        resultSet.getString("found_item_status"),
                        resultSet.getString("recovery_status"),
                        resultSet.getBoolean("is_valuable"),
                        imagesForReport(resultSet.getLong("report_id"))));
        long totalItems = total == null ? 0 : total;
        int totalPages = totalItems == 0 ? 0 : (int) ((totalItems + size - 1) / size);
        return new ReportPage<>(content, page, size, totalItems, totalPages);
    }

    public Optional<ReportState> findState(long reportId) {
        return jdbc.query(
                        stateSelect() + "WHERE r.report_id = ?",
                        (resultSet, rowNumber) -> mapState(resultSet),
                        reportId)
                .stream()
                .findFirst();
    }

    public Optional<ReportState> findStateForUpdate(long reportId) {
        return jdbc.query(
                        stateSelect() + "WHERE r.report_id = ? FOR UPDATE",
                        (resultSet, rowNumber) -> mapState(resultSet),
                        reportId)
                .stream()
                .findFirst();
    }

    private String stateSelect() {
        return """
                SELECT r.report_id, r.reporter_id, r.report_kind, r.publication_status,
                       l.recovery_status, f.found_item_status,
                       COALESCE(f.is_valuable, FALSE) AS is_valuable
                FROM item_reports r
                LEFT JOIN lost_report_details l ON l.report_id = r.report_id
                LEFT JOIN found_report_details f ON f.report_id = r.report_id
                """;
    }

    private ReportState mapState(java.sql.ResultSet resultSet) throws java.sql.SQLException {
        return new ReportState(
                resultSet.getLong("report_id"),
                resultSet.getLong("reporter_id"),
                resultSet.getString("report_kind"),
                resultSet.getString("publication_status"),
                resultSet.getString("recovery_status"),
                resultSet.getString("found_item_status"),
                resultSet.getBoolean("is_valuable"));
    }

    public boolean hasActiveClaim(long foundReportId) {
        Integer count = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM claims
                WHERE found_report_id = ?
                  AND status IN ('PENDING', 'UNDER_REVIEW', 'ADDITIONAL_INFO_REQUESTED', 'APPROVED')
                """,
                Integer.class,
                foundReportId);
        return count != null && count > 0;
    }

    public void changeLostRecoveryStatus(long reportId, String expectedStatus, String newStatus) {
        int changed = jdbc.update(
                """
                UPDATE lost_report_details
                SET recovery_status = ?
                WHERE report_id = ? AND recovery_status = ?
                """,
                newStatus,
                reportId,
                expectedStatus);
        if (changed != 1) {
            throw new IllegalStateException("Lost-item recovery status changed concurrently.");
        }
    }

    public void updateCommonReport(
            long reportId,
            String title,
            String description,
            long categoryId,
            Long eventLocationId,
            String eventLocationDescription,
            LocalDateTime occurredAt) {
        jdbc.update(
                """
                UPDATE item_reports
                SET title = ?, public_description = ?, category_id = ?,
                    event_location_id = ?, event_location_description = ?, occurred_at = ?
                WHERE report_id = ?
                """,
                title,
                description,
                categoryId,
                eventLocationId,
                eventLocationDescription,
                Timestamp.valueOf(occurredAt),
                reportId);
    }

    public void updateLostPrivateDetails(long reportId, String privateIdentifiers) {
        jdbc.update(
                "UPDATE lost_report_details SET private_identifiers = ? WHERE report_id = ?",
                privateIdentifiers,
                reportId);
    }

    public void updateFoundDetails(long reportId, String privateIdentifiers, String foundStatus) {
        updateFoundDetails(reportId, privateIdentifiers, foundStatus, false);
    }

    public void updateFoundDetails(
            long reportId,
            String privateIdentifiers,
            String foundStatus,
            boolean valuable) {
        jdbc.update(
                """
                UPDATE found_report_details
                SET private_identifiers = ?, found_item_status = ?, is_valuable = ?
                WHERE report_id = ?
                """,
                privateIdentifiers,
                foundStatus,
                valuable,
                reportId);
    }

    public List<ReportImageResponse> imagesForReport(long reportId) {
        return jdbc.query(
                """
                SELECT image_id, media_type, size_bytes, alt_text, uploaded_at
                FROM item_images
                WHERE report_id = ?
                ORDER BY uploaded_at ASC, image_id ASC
                """,
                (resultSet, rowNumber) -> new ReportImageResponse(
                        resultSet.getLong("image_id"),
                        resultSet.getString("media_type"),
                        resultSet.getLong("size_bytes"),
                        resultSet.getString("alt_text"),
                        localDateTime(resultSet.getTimestamp("uploaded_at"))),
                reportId);
    }

    public long createImage(
            long reportId,
            long uploadedBy,
            String objectKey,
            String mediaType,
            long sizeBytes,
            String sha256Hex,
            String altText) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    """
                    INSERT INTO item_images
                        (report_id, uploaded_by, object_key, media_type, size_bytes, sha256_hex, alt_text)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """,
                    Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, reportId);
            statement.setLong(2, uploadedBy);
            statement.setString(3, objectKey);
            statement.setString(4, mediaType);
            statement.setLong(5, sizeBytes);
            statement.setString(6, sha256Hex);
            statement.setString(7, altText);
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("The database did not return an image identifier.");
        }
        return key.longValue();
    }

    public Optional<ImageRow> findImage(long reportId, long imageId) {
        return jdbc.query(
                        """
                        SELECT image_id, report_id, object_key, media_type, size_bytes, alt_text, uploaded_at
                        FROM item_images
                        WHERE report_id = ? AND image_id = ?
                        """,
                        (resultSet, rowNumber) -> new ImageRow(
                                resultSet.getLong("image_id"),
                                resultSet.getLong("report_id"),
                                resultSet.getString("object_key"),
                                resultSet.getString("media_type"),
                                resultSet.getLong("size_bytes"),
                                resultSet.getString("alt_text"),
                                localDateTime(resultSet.getTimestamp("uploaded_at"))),
                        reportId,
                        imageId)
                .stream()
                .findFirst();
    }

    public int imageCount(long reportId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM item_images WHERE report_id = ?",
                Integer.class,
                reportId);
        return count == null ? 0 : count;
    }

    public boolean deleteImage(long reportId, long imageId) {
        return jdbc.update(
                "DELETE FROM item_images WHERE report_id = ? AND image_id = ?",
                reportId,
                imageId) == 1;
    }

    public record ImageRow(
            long imageId,
            long reportId,
            String objectKey,
            String mediaType,
            long sizeBytes,
            String altText,
            LocalDateTime uploadedAt) {
    }

    public void changePublicationStatus(long reportId, String expectedStatus, String nextStatus) {
        int changed = jdbc.update(
                """
                UPDATE item_reports
                SET publication_status = ?
                WHERE report_id = ? AND publication_status = ?
                """,
                nextStatus,
                reportId,
                expectedStatus);
        if (changed != 1) {
            throw new IllegalStateException("Report status changed concurrently.");
        }
    }

    public void audit(long actorId, String action, long reportId, String summary) {
        jdbc.update(
                """
                INSERT INTO audit_logs (actor_id, action_code, resource_type, resource_id, event_summary)
                VALUES (?, ?, 'REPORT', ?, ?)
                """,
                actorId,
                action,
                reportId,
                summary);
    }

    public record StorageArrangementPolicy(
            long arrangementId,
            String code,
            boolean requiresCustodian,
            boolean reporterMayBeCustodian,
            boolean requiresStorageLocation) {
    }

    public record ReportState(
            long reportId,
            long reporterId,
            String kind,
            String publicationStatus,
            String recoveryStatus,
            String foundItemStatus,
            boolean valuable) {
    }

    public record PublicSearchFilter(
            String kind,
            String keyword,
            Long categoryId,
            Long locationId,
            String locationKeyword,
            LocalDateTime from,
            LocalDateTime to,
            int page,
            int size,
            String sort,
            String direction) {
    }

    private Long nullableLong(java.sql.ResultSet resultSet, String column) throws java.sql.SQLException {
        long value = resultSet.getLong(column);
        return resultSet.wasNull() ? null : value;
    }

    private LocalDateTime localDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    private LocalDateTime nullableDateTime(java.sql.ResultSet resultSet, String column)
            throws java.sql.SQLException {
        Timestamp value = resultSet.getTimestamp(column);
        return value == null ? null : value.toLocalDateTime();
    }
}
