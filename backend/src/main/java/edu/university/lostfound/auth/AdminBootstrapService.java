package edu.university.lostfound.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminBootstrapService {

    private final JdbcTemplate jdbc;
    private final UserAccountService userAccounts;
    private final UserRepository users;
    private final String bootstrapSecret;

    public AdminBootstrapService(
            JdbcTemplate jdbc,
            UserAccountService userAccounts,
            UserRepository users,
            @Value("${app.bootstrap.secret:}") String bootstrapSecret) {
        this.jdbc = jdbc;
        this.userAccounts = userAccounts;
        this.users = users;
        this.bootstrapSecret = bootstrapSecret;
    }

    @Transactional
    public AuthUserResponse provisionFirstAdministrator(
            AdminBootstrapRequest request,
            String suppliedSecret) {
        if (bootstrapSecret.isBlank()) {
            throw new AuthApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "ADMIN_BOOTSTRAP_DISABLED",
                    "Initial administrator provisioning is not enabled.");
        }
        if (!matchesSecret(bootstrapSecret, suppliedSecret)) {
            throw new AuthApiException(
                    HttpStatus.UNAUTHORIZED,
                    "INVALID_BOOTSTRAP_SECRET",
                    "Initial administrator provisioning was rejected.");
        }

        Boolean alreadyCompleted = jdbc.queryForObject(
                """
                SELECT completed_at IS NOT NULL
                FROM admin_bootstrap_state
                WHERE singleton_id = 1
                FOR UPDATE
                """,
                Boolean.class);
        if (Boolean.TRUE.equals(alreadyCompleted)) {
            throw new AuthApiException(
                    HttpStatus.CONFLICT,
                    "ADMIN_ALREADY_PROVISIONED",
                    "Initial administrator setup has already been completed.");
        }

        AuthUserResponse created = userAccounts.register(
                new RegisterRequest(request.email(), request.displayName(), request.password()));
        users.assignRole(created.userId(), "ADMIN", created.userId());

        int updated = jdbc.update(
                """
                UPDATE admin_bootstrap_state
                SET completed_at = CURRENT_TIMESTAMP(6), completed_by = ?
                WHERE singleton_id = 1 AND completed_at IS NULL
                """,
                created.userId());
        if (updated != 1) {
            throw new AuthApiException(
                    HttpStatus.CONFLICT,
                    "ADMIN_ALREADY_PROVISIONED",
                    "Initial administrator setup has already been completed.");
        }

        jdbc.update(
                """
                INSERT INTO audit_logs (actor_id, action_code, resource_type, resource_id, event_summary)
                VALUES (?, 'ADMIN_BOOTSTRAPPED', 'USER', ?, 'First administrator provisioned')
                """,
                created.userId(),
                created.userId());

        return users.findById(created.userId())
                .map(AuthUserResponse::from)
                .orElseThrow(() -> new IllegalStateException("Provisioned administrator could not be reloaded."));
    }

    private boolean matchesSecret(String expected, String supplied) {
        if (supplied == null) {
            return false;
        }
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                supplied.getBytes(StandardCharsets.UTF_8));
    }
}
