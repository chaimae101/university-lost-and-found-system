package edu.university.lostfound.claims;

import java.time.LocalDateTime;

public record AdminClaimSummaryResponse(
        long claimId,
        long foundReportId,
        String reportTitle,
        long claimantId,
        String claimantDisplayName,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
