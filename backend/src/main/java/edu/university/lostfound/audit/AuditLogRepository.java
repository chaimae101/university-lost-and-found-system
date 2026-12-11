package edu.university.lostfound.audit;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AuditLogRepository {

    private final JdbcTemplate jdbc;

    public AuditLogRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<AuditLogResponse> list(
            String actionCode,
            String resourceType,
            Long resourceId,
            Long actorId,
            LocalDateTime fromInclusive,
            LocalDateTime toExclusive,
            int limit,
            long offset) {
        StringBuilder sql = new StringBuilder("""
                SELECT a.audit_id, a.actor_id, u.display_name, a.action_code,
                       a.resource_type, a.resource_id, a.event_summary, a.occurred_at
                FROM audit_logs a
                LEFT JOIN users u ON u.user_id = a.actor_id
                """);
        List<Object> arguments = new ArrayList<>();
        appendFilters(
                sql,
                arguments,
                actionCode,
                resourceType,
                resourceId,
                actorId,
                fromInclusive,
                toExclusive);
        sql.append(" ORDER BY a.occurred_at DESC, a.audit_id DESC LIMIT ? OFFSET ?");
        arguments.add(limit);
        arguments.add(offset);
        return jdbc.query(
                sql.toString(),
                (resultSet, rowNumber) -> new AuditLogResponse(
                        resultSet.getLong("audit_id"),
                        nullableLong(resultSet, "actor_id"),
                        resultSet.getString("display_name"),
                        resultSet.getString("action_code"),
                        resultSet.getString("resource_type"),
                        nullableLong(resultSet, "resource_id"),
                        resultSet.getString("event_summary"),
                        localDateTime(resultSet.getTimestamp("occurred_at"))),
                arguments.toArray());
    }

    public long count(
            String actionCode,
            String resourceType,
            Long resourceId,
            Long actorId,
            LocalDateTime fromInclusive,
            LocalDateTime toExclusive) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM audit_logs a");
        List<Object> arguments = new ArrayList<>();
        appendFilters(
                sql,
                arguments,
                actionCode,
                resourceType,
                resourceId,
                actorId,
                fromInclusive,
                toExclusive);
        Long count = jdbc.queryForObject(sql.toString(), Long.class, arguments.toArray());
        return count == null ? 0 : count;
    }

    private void appendFilters(
            StringBuilder sql,
            List<Object> arguments,
            String actionCode,
            String resourceType,
            Long resourceId,
            Long actorId,
            LocalDateTime fromInclusive,
            LocalDateTime toExclusive) {
        List<String> clauses = new ArrayList<>();
        if (actionCode != null) {
            clauses.add("a.action_code = ?");
            arguments.add(actionCode);
        }
        if (resourceType != null) {
            clauses.add("a.resource_type = ?");
            arguments.add(resourceType);
        }
        if (resourceId != null) {
            clauses.add("a.resource_id = ?");
            arguments.add(resourceId);
        }
        if (actorId != null) {
            clauses.add("a.actor_id = ?");
            arguments.add(actorId);
        }
        if (fromInclusive != null) {
            clauses.add("a.occurred_at >= ?");
            arguments.add(Timestamp.valueOf(fromInclusive));
        }
        if (toExclusive != null) {
            clauses.add("a.occurred_at < ?");
            arguments.add(Timestamp.valueOf(toExclusive));
        }
        if (!clauses.isEmpty()) {
            sql.append(" WHERE ").append(String.join(" AND ", clauses));
        }
    }

    private Long nullableLong(java.sql.ResultSet resultSet, String column)
            throws java.sql.SQLException {
        long value = resultSet.getLong(column);
        return resultSet.wasNull() ? null : value;
    }

    private LocalDateTime localDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}
