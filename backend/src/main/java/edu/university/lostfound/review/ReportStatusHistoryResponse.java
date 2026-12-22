package edu.university.lostfound.review;

import java.time.LocalDateTime;

public record ReportStatusHistoryResponse(
        long historyId,
        String fromStatus,
        String toStatus,
        Long changedBy,
        String changedByName,
        String reason,
        LocalDateTime changedAt) {
}
