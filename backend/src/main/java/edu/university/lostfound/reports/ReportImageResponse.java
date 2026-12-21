package edu.university.lostfound.reports;

import java.time.LocalDateTime;

public record ReportImageResponse(
        long imageId,
        String mediaType,
        long sizeBytes,
        String altText,
        LocalDateTime uploadedAt,
        ReportImageOrigin imageOrigin) {
}
