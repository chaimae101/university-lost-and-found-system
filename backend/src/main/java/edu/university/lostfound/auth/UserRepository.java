package edu.university.lostfound.auth;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {

    private static final String USER_SELECT = """
            SELECT user_id, email, password_hash, display_name, university_id,
                   affiliation_type, department, affiliation_status, verification_note,
                   verified_by, verified_at, account_status, auth_version
            FROM users
            """;

    private final JdbcTemplate jdbc;

    public UserRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<AuthUser> findByEmail(String normalizedEmail) {
        return jdbc.query(
                        USER_SELECT + " WHERE email = ?",
                        (resultSet, rowNumber) -> mapUser(resultSet),
                        normalizedEmail)
                .stream()
                .findFirst()
                .map(this::attachRoles);
    }

    public Optional<AuthUser> findById(long userId) {
        return jdbc.query(
                        USER_SELECT + " WHERE user_id = ?",
                        (resultSet, rowNumber) -> mapUser(resultSet),
                        userId)
                .stream()
                .findFirst()
                .map(this::attachRoles);
    }

    public boolean universityIdExists(String universityId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE university_id = ?",
                Integer.class,
                universityId);
        return count != null && count > 0;
    }

    public long create(String email, String passwordHash, String displayName) {
        return create(email, passwordHash, displayName, null, null, null);
    }

    public long create(
            String email,
            String passwordHash,
            String displayName,
            String universityId,
            String affiliationType,
            String department) {
        PreparedStatementCreator statement = connection -> {
            PreparedStatement preparedStatement = connection.prepareStatement(
                    """
                    INSERT INTO users
                        (email, password_hash, display_name, university_id,
                         affiliation_type, department, affiliation_status)
                    VALUES (?, ?, ?, ?, ?, ?, 'UNVERIFIED')
                    """,
                    Statement.RETURN_GENERATED_KEYS);
            preparedStatement.setString(1, email);
            preparedStatement.setString(2, passwordHash);
            preparedStatement.setString(3, displayName);
            preparedStatement.setString(4, blankToNull(universityId));
            preparedStatement.setString(5, affiliationType == null ? "STUDENT" : affiliationType);
            preparedStatement.setString(6, blankToNull(department));
            return preparedStatement;
        };
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(statement, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("The database did not return a user identifier.");
        }
        return key.longValue();
    }

    public boolean updateProfile(
            long userId,
            String displayName,
            String universityId,
            String affiliationType,
            String department,
            boolean resetVerification) {
        return jdbc.update(
                """
                UPDATE users
                SET display_name = ?,
                    university_id = ?,
                    affiliation_type = ?,
                    department = ?,
                    affiliation_status = CASE WHEN ? THEN 'UNVERIFIED' ELSE affiliation_status END,
                    verification_note = CASE WHEN ? THEN NULL ELSE verification_note END,
                    verified_by = CASE WHEN ? THEN NULL ELSE verified_by END,
                    verified_at = CASE WHEN ? THEN NULL ELSE verified_at END
                WHERE user_id = ? AND account_status = 'ACTIVE'
                """,
                displayName,
                blankToNull(universityId),
                affiliationType == null ? "STUDENT" : affiliationType,
                blankToNull(department),
                resetVerification,
                resetVerification,
                resetVerification,
                resetVerification,
                userId) == 1;
    }

    public boolean updateDisplayName(long userId, String displayName) {
        return jdbc.update(
                """
                UPDATE users
                SET display_name = ?
                WHERE user_id = ? AND account_status = 'ACTIVE'
                """,
                displayName,
                userId) == 1;
    }

    public void assignRole(long userId, String roleCode, Long assignedBy) {
        int inserted = jdbc.update(
                """
                INSERT INTO user_roles (user_id, role_id, assigned_by)
                SELECT ?, role_id, ?
                FROM roles
                WHERE role_code = ?
                """,
                userId,
                assignedBy,
                roleCode);
        if (inserted != 1) {
            throw new IllegalStateException("Required role is missing from reference data: " + roleCode);
        }
    }

    public boolean removeRole(long userId, String roleCode) {
        return jdbc.update(
                """
                DELETE ur
                FROM user_roles ur
                JOIN roles r ON r.role_id = ur.role_id
                WHERE ur.user_id = ? AND r.role_code = ?
                """,
                userId,
                roleCode) > 0;
    }

    public List<String> findRoleCodes(long userId) {
        return jdbc.queryForList(
                """
                SELECT r.role_code
                FROM roles r
                JOIN user_roles ur ON ur.role_id = r.role_id
                WHERE ur.user_id = ?
                ORDER BY r.role_code
                """,
                String.class,
                userId);
    }

    public List<AccountRow> searchAccounts(
            String query,
            String role,
            String status,
            String affiliation,
            int limit,
            long offset) {
        StringBuilder sql = new StringBuilder("""
                SELECT u.user_id, u.email, u.display_name, u.university_id,
                       u.affiliation_type, u.department, u.affiliation_status,
                       u.verification_note, u.verified_by, u.verified_at,
                       u.account_status, u.created_at
                FROM users u
                """);
        List<Object> arguments = new java.util.ArrayList<>();
        appendAccountFilters(sql, arguments, query, role, status, affiliation);
        sql.append(" ORDER BY u.created_at DESC, u.user_id DESC LIMIT ? OFFSET ?");
        arguments.add(limit);
        arguments.add(offset);
        return jdbc.query(
                sql.toString(),
                (resultSet, rowNumber) -> new AccountRow(
                        resultSet.getLong("user_id"),
                        resultSet.getString("email"),
                        resultSet.getString("display_name"),
                        resultSet.getString("university_id"),
                        resultSet.getString("affiliation_type"),
                        resultSet.getString("department"),
                        resultSet.getString("affiliation_status"),
                        resultSet.getString("verification_note"),
                        nullableLong(resultSet, "verified_by"),
                        localDateTime(resultSet.getTimestamp("verified_at")),
                        resultSet.getString("account_status"),
                        localDateTime(resultSet.getTimestamp("created_at"))),
                arguments.toArray());
    }

    public long countAccounts(String query, String role, String status, String affiliation) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM users u");
        List<Object> arguments = new java.util.ArrayList<>();
        appendAccountFilters(sql, arguments, query, role, status, affiliation);
        Long count = jdbc.queryForObject(sql.toString(), Long.class, arguments.toArray());
        return count == null ? 0 : count;
    }

    public Optional<AccountRow> findAccount(long userId) {
        return jdbc.query(
                        """
                        SELECT user_id, email, display_name, university_id,
                               affiliation_type, department, affiliation_status,
                               verification_note, verified_by, verified_at, account_status, created_at
                        FROM users
                        WHERE user_id = ?
                        """,
                        (resultSet, rowNumber) -> new AccountRow(
                                resultSet.getLong("user_id"),
                                resultSet.getString("email"),
                                resultSet.getString("display_name"),
                                resultSet.getString("university_id"),
                                resultSet.getString("affiliation_type"),
                                resultSet.getString("department"),
                                resultSet.getString("affiliation_status"),
                                resultSet.getString("verification_note"),
                                nullableLong(resultSet, "verified_by"),
                                localDateTime(resultSet.getTimestamp("verified_at")),
                                resultSet.getString("account_status"),
                                localDateTime(resultSet.getTimestamp("created_at"))),
                        userId)
                .stream()
                .findFirst();
    }

    public Set<Long> findAdministratorIds() {
        return Set.copyOf(jdbc.queryForList(
                """
                SELECT DISTINCT ur.user_id
                FROM user_roles ur
                JOIN roles r ON r.role_id = ur.role_id
                JOIN users u ON u.user_id = ur.user_id
                WHERE r.role_code = 'ADMIN' AND u.account_status = 'ACTIVE'
                """,
                Long.class));
    }

    /** Active administrators and staff members who review newly submitted claims. */
    public Set<Long> findReviewerIds() {
        return Set.copyOf(jdbc.queryForList(
                """
                SELECT DISTINCT ur.user_id
                FROM user_roles ur
                JOIN roles r ON r.role_id = ur.role_id
                JOIN users u ON u.user_id = ur.user_id
                WHERE r.role_code IN ('ADMIN', 'STAFF') AND u.account_status = 'ACTIVE'
                """,
                Long.class));
    }

    /** Only active administrators count for the last-administrator safeguard. */
    public int countAdministrators() {
        Integer count = jdbc.queryForObject(
                """
                SELECT COUNT(DISTINCT ur.user_id)
                FROM user_roles ur
                JOIN roles r ON r.role_id = ur.role_id
                JOIN users u ON u.user_id = ur.user_id
                WHERE r.role_code = 'ADMIN' AND u.account_status = 'ACTIVE'
                """,
                Integer.class);
        return count == null ? 0 : count;
    }

    /** Session metadata checked on every JWT validation. */
    public Optional<SessionState> findSessionState(long userId) {
        return jdbc.query(
                        "SELECT account_status, auth_version FROM users WHERE user_id = ?",
                        (resultSet, rowNumber) -> new SessionState(
                                resultSet.getString("account_status"),
                                resultSet.getInt("auth_version")),
                        userId)
                .stream()
                .findFirst();
    }

    /** Invalidate every JWT issued before a suspension, reactivation or role change. */
    public boolean bumpAuthVersion(long userId) {
        return jdbc.update(
                "UPDATE users SET auth_version = auth_version + 1 WHERE user_id = ?",
                userId) == 1;
    }

    public boolean updateAccountStatus(long userId, String status) {
        return jdbc.update(
                "UPDATE users SET account_status = ? WHERE user_id = ?",
                status,
                userId) == 1;
    }

    public boolean updateVerification(
            long userId,
            String status,
            String note,
            Long verifiedBy) {
        return jdbc.update(
                """
                UPDATE users
                SET affiliation_status = ?,
                    verification_note = ?,
                    verified_by = ?,
                    verified_at = CASE WHEN ? = 'VERIFIED' THEN CURRENT_TIMESTAMP(6) ELSE NULL END
                WHERE user_id = ?
                """,
                status,
                blankToNull(note),
                verifiedBy,
                status,
                userId) == 1;
    }

    private void appendAccountFilters(
            StringBuilder sql,
            List<Object> arguments,
            String query,
            String role,
            String status,
            String affiliation) {
        List<String> clauses = new java.util.ArrayList<>();
        if (query != null) {
            clauses.add("(u.email LIKE ? OR u.display_name LIKE ? OR u.university_id LIKE ?)");
            String term = "%" + query + "%";
            arguments.add(term);
            arguments.add(term);
            arguments.add(term);
        }
        if (status != null) {
            clauses.add("u.account_status = ?");
            arguments.add(status);
        }
        if (affiliation != null) {
            clauses.add("u.affiliation_type = ?");
            arguments.add(affiliation);
        }
        if (role != null) {
            clauses.add("""
                    EXISTS (
                        SELECT 1
                        FROM user_roles ur
                        JOIN roles r ON r.role_id = ur.role_id
                        WHERE ur.user_id = u.user_id AND r.role_code = ?
                    )
                    """);
            arguments.add(role);
        }
        if (!clauses.isEmpty()) {
            sql.append(" WHERE ").append(String.join(" AND ", clauses));
        }
    }

    private AuthUser mapUser(java.sql.ResultSet resultSet) throws java.sql.SQLException {
        return new AuthUser(
                resultSet.getLong("user_id"),
                resultSet.getString("email"),
                resultSet.getString("password_hash"),
                resultSet.getString("display_name"),
                resultSet.getString("university_id"),
                resultSet.getString("affiliation_type"),
                resultSet.getString("department"),
                resultSet.getString("affiliation_status"),
                resultSet.getString("verification_note"),
                nullableLong(resultSet, "verified_by"),
                localDateTime(resultSet.getTimestamp("verified_at")),
                resultSet.getString("account_status"),
                resultSet.getInt("auth_version"),
                List.of());
    }

    private AuthUser attachRoles(AuthUser user) {
        return new AuthUser(
                user.userId(),
                user.email(),
                user.passwordHash(),
                user.displayName(),
                user.universityId(),
                user.affiliationType(),
                user.department(),
                user.affiliationStatus(),
                user.verificationNote(),
                user.verifiedBy(),
                user.verifiedAt(),
                user.accountStatus(),
                user.authVersion(),
                findRoleCodes(user.userId()));
    }

    public record SessionState(String accountStatus, int authVersion) {
    }

    private Long nullableLong(java.sql.ResultSet resultSet, String column) throws java.sql.SQLException {
        long value = resultSet.getLong(column);
        return resultSet.wasNull() ? null : value;
    }

    private LocalDateTime localDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public record AccountRow(
            long userId,
            String email,
            String displayName,
            String universityId,
            String affiliationType,
            String department,
            String affiliationStatus,
            String verificationNote,
            Long verifiedBy,
            LocalDateTime verifiedAt,
            String accountStatus,
            LocalDateTime createdAt) {
    }
}
