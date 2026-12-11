package edu.university.lostfound.notifications;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class NotificationRepository {

    private static final String SELECT_NOTIFICATION = """
            SELECT notification_id, event_type, title, body, report_id, claim_id,
                   suggestion_id, created_at, read_at
            FROM notifications
            """;

    private final JdbcTemplate jdbc;

    public NotificationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<NotificationResponse> listForUser(
            long recipientId,
            boolean unreadOnly,
            int limit,
            long offset) {
        StringBuilder sql = new StringBuilder(SELECT_NOTIFICATION)
                .append(" WHERE recipient_id = ?");
        List<Object> arguments = new ArrayList<>();
        arguments.add(recipientId);
        if (unreadOnly) {
            sql.append(" AND read_at IS NULL");
        }
        sql.append(" ORDER BY created_at DESC, notification_id DESC LIMIT ? OFFSET ?");
        arguments.add(limit);
        arguments.add(offset);
        return jdbc.query(
                sql.toString(),
                (resultSet, rowNumber) -> mapNotification(resultSet),
                arguments.toArray());
    }

    public long countForUser(long recipientId, boolean unreadOnly) {
        String sql = "SELECT COUNT(*) FROM notifications WHERE recipient_id = ?"
                + (unreadOnly ? " AND read_at IS NULL" : "");
        Long count = jdbc.queryForObject(sql, Long.class, recipientId);
        return count == null ? 0 : count;
    }

    public long unreadCount(long recipientId) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE recipient_id = ? AND read_at IS NULL",
                Long.class,
                recipientId);
        return count == null ? 0 : count;
    }

    public Optional<NotificationResponse> findForUser(long notificationId, long recipientId) {
        return jdbc.query(
                        SELECT_NOTIFICATION + " WHERE notification_id = ? AND recipient_id = ?",
                        (resultSet, rowNumber) -> mapNotification(resultSet),
                        notificationId,
                        recipientId)
                .stream()
                .findFirst();
    }

    public boolean markRead(long notificationId, long recipientId) {
        return jdbc.update(
                """
                UPDATE notifications
                SET read_at = COALESCE(read_at, CURRENT_TIMESTAMP(6))
                WHERE notification_id = ? AND recipient_id = ?
                """,
                notificationId,
                recipientId) > 0;
    }

    public int markAllRead(long recipientId) {
        return jdbc.update(
                """
                UPDATE notifications
                SET read_at = CURRENT_TIMESTAMP(6)
                WHERE recipient_id = ? AND read_at IS NULL
                """,
                recipientId);
    }

    public void create(
            long recipientId,
            String eventType,
            String title,
            String body,
            Long reportId,
            Long claimId,
            Long suggestionId) {
        jdbc.update(
                """
                INSERT INTO notifications
                    (recipient_id, event_type, title, body, report_id, claim_id, suggestion_id)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                recipientId,
                eventType,
                title,
                body,
                reportId,
                claimId,
                suggestionId);
    }

    private NotificationResponse mapNotification(ResultSet resultSet) throws SQLException {
        return new NotificationResponse(
                resultSet.getLong("notification_id"),
                resultSet.getString("event_type"),
                resultSet.getString("title"),
                resultSet.getString("body"),
                nullableLong(resultSet, "report_id"),
                nullableLong(resultSet, "claim_id"),
                nullableLong(resultSet, "suggestion_id"),
                localDateTime(resultSet.getTimestamp("created_at")),
                localDateTime(resultSet.getTimestamp("read_at")));
    }

    private Long nullableLong(ResultSet resultSet, String column) throws SQLException {
        long value = resultSet.getLong(column);
        return resultSet.wasNull() ? null : value;
    }

    private LocalDateTime localDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}
