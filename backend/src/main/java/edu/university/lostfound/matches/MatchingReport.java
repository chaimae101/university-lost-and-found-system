package edu.university.lostfound.matches;

import java.time.LocalDateTime;

public record MatchingReport(
        long reportId,
        String reportKind,
        long reporterId,
        long categoryId,
        String categoryCode,
        String categoryName,
        String title,
        String publicDescription,
        Long eventLocationId,
        String eventLocationDescription,
        LocalDateTime occurredAt,
        String publicationStatus,
        LocalDateTime expiresAt,
        String recoveryStatus,
        String foundItemStatus) {
}
