package edu.university.lostfound.matches;

import java.time.LocalDateTime;

public record MatchReviewHistoryResponse(
        long historyId,
        String fromStatus,
        String toStatus,
        long changedBy,
        String reason,
        LocalDateTime changedAt) {
}
