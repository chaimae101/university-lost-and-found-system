package edu.university.lostfound.auth;

import java.time.Instant;

public record ApiError(
        Instant timestamp,
        int status,
        String code,
        String message) {
}
