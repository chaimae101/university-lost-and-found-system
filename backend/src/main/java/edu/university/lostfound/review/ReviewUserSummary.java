package edu.university.lostfound.review;

import java.util.List;

public record ReviewUserSummary(
        long userId,
        String displayName,
        String email,
        String universityId,
        String affiliationType,
        String department,
        String affiliationStatus,
        String accountStatus,
        List<String> roles) {
}
