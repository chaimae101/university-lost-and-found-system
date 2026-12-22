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
        List<MatchingImage> images,
        boolean eventLocationUnknown) {

    public MatchingReport {
        images = images == null ? List.of() : List.copyOf(images);
    }

    public MatchingReport(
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
        this(reportId, reportKind, reporterId, categoryId, categoryCode, categoryName, title,
                publicDescription, eventLocationId, eventLocationDescription, occurredAt,
                publicationStatus, expiresAt, recoveryStatus, foundItemStatus, images, false);
    }
}
