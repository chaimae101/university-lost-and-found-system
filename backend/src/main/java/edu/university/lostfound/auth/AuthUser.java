package edu.university.lostfound.auth;

import java.time.LocalDateTime;
import java.util.List;

public record AuthUser(
        long userId,
        String email,
        String passwordHash,
        String displayName,
        String universityId,
        String affiliationType,
        String department,
        String affiliationStatus,
        String verificationNote,
        Long verifiedBy,
        LocalDateTime verifiedAt,
        String accountStatus,
        int authVersion,
        List<String> roles) {
}
