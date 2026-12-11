package edu.university.lostfound.handovers;

import java.time.LocalDateTime;

public record HandoverSummaryResponse(
        long handoverId,
        long foundReportId,
        long claimId,
        String reportTitle,
        String outcome,
        LocalDateTime scheduledAt,
        LocalDateTime completedAt,
        String collectionInstructions,
        LocalDateTime createdAt) {
}
