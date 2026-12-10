package edu.university.lostfound.auth;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {

    private final JdbcTemplate jdbc;

    public UserRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<AuthUser> findByEmail(String normalizedEmail) {
        return jdbc.query(
                        """
                        SELECT user_id, email, password_hash, display_name,
                               affiliation_status, account_status
                        FROM users
                        WHERE email = ?
                        """,
                        (resultSet, rowNumber) -> new AuthUser(
                                resultSet.getLong("user_id"),
                                resultSet.getString("email"),
                                resultSet.getString("password_hash"),
                                resultSet.getString("display_name"),
                                resultSet.getString("affiliation_status"),
                                resultSet.getString("account_status"),
                                List.of()),
                        normalizedEmail)
                .stream()
                .findFirst()
                .map(this::attachRoles);
    }

    public Optional<AuthUser> findById(long userId) {
        return jdbc.query(
                        """
                        SELECT user_id, email, password_hash, display_name,
                               affiliation_status, account_status
                        FROM users
                        WHERE user_id = ?
                        """,
                        (resultSet, rowNumber) -> new AuthUser(
                                resultSet.getLong("user_id"),
                                resultSet.getString("email"),
                                resultSet.getString("password_hash"),
                                resultSet.getString("display_name"),
                                resultSet.getString("affiliation_status"),
                                resultSet.getString("account_status"),
                                List.of()),
                        userId)
                .stream()
                .findFirst()
                .map(this::attachRoles);
    }

    public long create(String email, String passwordHash, String displayName) {
        PreparedStatementCreator statement = connection -> {
            PreparedStatement preparedStatement = connection.prepareStatement(
                    """
                    INSERT INTO users (email, password_hash, display_name)
                    VALUES (?, ?, ?)
                    """,
                    Statement.RETURN_GENERATED_KEYS);
            preparedStatement.setString(1, email);
            preparedStatement.setString(2, passwordHash);
            preparedStatement.setString(3, displayName);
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

    private AuthUser attachRoles(AuthUser user) {
        return new AuthUser(
                user.userId(),
                user.email(),
                user.passwordHash(),
                user.displayName(),
                user.affiliationStatus(),
                user.accountStatus(),
                findRoleCodes(user.userId()));
    }
}
