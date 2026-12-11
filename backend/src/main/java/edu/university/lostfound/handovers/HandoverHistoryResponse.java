package edu.university.lostfound.handovers;

import java.time.LocalDateTime;

public record HandoverHistoryResponse(
        long historyId,
        String fromOutcome,
        String toOutcome,
        long changedBy,
        String reason,
        LocalDateTime changedAt) {
}
