package edu.university.lostfound.reports;

import java.time.LocalDateTime;
import java.util.List;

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
        String foundItemStatus,
        String recoveryStatus,
        boolean valuable,
        List<ReportImageResponse> images,
        ReportImageOrigin imageOrigin,
        String defaultImageKey,
        boolean eventLocationUnknown) {
}
