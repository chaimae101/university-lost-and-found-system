package edu.university.lostfound.safekeeping;

import java.time.LocalDateTime;

public record CustodyEventResponse(
        long custodyEventId,
        String eventType,
        String arrangementCode,
        String arrangementName,
        Long storageLocationId,
        String storageLocationCode,
        String storageLocationName,
        Long custodianUserId,
        String custodianDisplayName,
        long recordedBy,
        String notes,
        LocalDateTime occurredAt,
        LocalDateTime recordedAt) {
}
