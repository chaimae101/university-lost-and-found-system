package edu.university.lostfound.handovers;

import java.time.LocalDateTime;
import java.util.List;

public record HandoverDetailsResponse(
        long handoverId,
        long foundReportId,
        String reportTitle,
        long claimId,
        long claimantId,
        String claimantDisplayName,
        String outcome,
        LocalDateTime scheduledAt,
        LocalDateTime completedAt,
        String collectionInstructions,
        String completionNotes,
        long recordedBy,
        LocalDateTime createdAt,
        List<HandoverHistoryResponse> history) {
}
