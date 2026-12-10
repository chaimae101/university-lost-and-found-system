package edu.university.lostfound.claims;

import java.time.LocalDateTime;

public record ClaimSummaryResponse(
        long claimId,
        long foundReportId,
        String reportTitle,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
