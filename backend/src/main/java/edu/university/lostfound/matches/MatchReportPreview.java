package edu.university.lostfound.matches;

import java.time.LocalDateTime;

public record MatchReportPreview(
        long reportId,
        String reportKind,
        String categoryCode,
        String categoryName,
        String title,
        String publicDescription,
        LocalDateTime occurredAt,
        String eventLocationDescription,
        String foundItemStatus,
        boolean eventLocationUnknown) {
}
