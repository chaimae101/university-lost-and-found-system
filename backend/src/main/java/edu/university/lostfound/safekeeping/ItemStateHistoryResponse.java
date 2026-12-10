package edu.university.lostfound.safekeeping;

import java.time.LocalDateTime;

public record ItemStateHistoryResponse(
        long historyId,
        String fromState,
        String toState,
        Long changedBy,
        String reason,
        LocalDateTime changedAt) {
}
