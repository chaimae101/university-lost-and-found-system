package edu.university.lostfound.auth;

import java.sql.Timestamp;
import java.time.Instant;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class TokenRevocationRepository {

    private final JdbcTemplate jdbc;

    public TokenRevocationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean isRevoked(String jti) {
        Integer matches = jdbc.queryForObject(
                "SELECT COUNT(*) FROM revoked_tokens WHERE jti = ?",
                Integer.class,
                jti);
        return matches != null && matches > 0;
    }

    public void revoke(String jti, long userId, Instant expiresAt) {
        jdbc.update(
                """
                INSERT INTO revoked_tokens (jti, user_id, expires_at)
                VALUES (?, ?, ?)
                """,
                jti,
                userId,
                Timestamp.from(expiresAt));
    }
}
