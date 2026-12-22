package edu.university.lostfound.reports;

import java.time.LocalDateTime;
import java.util.List;

public record OwnedReportResponse(
        long reportId,
        String reportKind,
        long categoryId,
        String categoryCode,
        String title,
        String publicDescription,
        LocalDateTime occurredAt,
        Long eventLocationId,
        String eventLocationDescription,
        String publicationStatus,
        String privateIdentifiers,
        String recoveryStatus,
        String foundItemStatus,
        String storageArrangementCode,
        Long storageLocationId,
        boolean valuable,
        List<ReportImageResponse> images,
        ReportImageOrigin imageOrigin,
        String defaultImageKey,
        boolean eventLocationUnknown) {
}
