package edu.university.lostfound.claims;

import java.time.LocalDateTime;

public record ClaimStatusHistoryResponse(
        long historyId,
        String fromStatus,
        String toStatus,
        Long changedBy,
        String decisionReason,
        LocalDateTime changedAt) {
}
