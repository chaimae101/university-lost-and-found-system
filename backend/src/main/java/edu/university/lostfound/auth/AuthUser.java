package edu.university.lostfound.auth;

import java.util.List;

public record AuthUser(
        long userId,
        String email,
        String passwordHash,
        String displayName,
        String affiliationStatus,
        String accountStatus,
        List<String> roles) {
}
