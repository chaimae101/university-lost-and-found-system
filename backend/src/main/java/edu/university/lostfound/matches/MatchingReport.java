package edu.university.lostfound.matches;

import java.time.LocalDateTime;
import java.util.List;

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
        String foundItemStatus,
        List<MatchingImage> images) {

    public MatchingReport {
        images = images == null ? List.of() : List.copyOf(images);
    }
}
