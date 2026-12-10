package edu.university.lostfound.reports;

import java.time.LocalDateTime;

public record PublicItemResponse(
        long reportId,
        String reportKind,
        String categoryCode,
        String categoryName,
        String title,
        String publicDescription,
        LocalDateTime occurredAt,
        String eventLocationDescription,
        String publicationStatus,
        String foundItemStatus) {
}
