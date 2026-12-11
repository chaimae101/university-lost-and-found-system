package edu.university.lostfound.handovers;

import java.time.LocalDateTime;

public record AdminHandoverSummaryResponse(
        long handoverId,
        long foundReportId,
        String reportTitle,
        long claimId,
        long claimantId,
        String claimantDisplayName,
        String outcome,
        LocalDateTime scheduledAt,
        LocalDateTime completedAt,
        LocalDateTime createdAt) {
}
