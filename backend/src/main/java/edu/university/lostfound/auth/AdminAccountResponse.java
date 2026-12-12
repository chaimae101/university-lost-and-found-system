package edu.university.lostfound.auth;

import java.time.LocalDateTime;
import java.util.List;

public record AdminAccountResponse(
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
        List<String> roles,
        LocalDateTime createdAt) {
}
