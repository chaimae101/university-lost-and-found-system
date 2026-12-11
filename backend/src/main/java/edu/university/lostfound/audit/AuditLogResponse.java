package edu.university.lostfound.audit;

import java.time.LocalDateTime;

public record AuditLogResponse(
        long auditId,
        Long actorId,
        String actorDisplayName,
        String actionCode,
        String resourceType,
        Long resourceId,
        String eventSummary,
        LocalDateTime occurredAt) {
}
