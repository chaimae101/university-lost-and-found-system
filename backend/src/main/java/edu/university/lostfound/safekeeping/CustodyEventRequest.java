package edu.university.lostfound.safekeeping;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CustodyEventRequest(
        @NotNull CustodyEventType eventType,
        @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{1,47}") String arrangementCode,
        @Positive Long storageLocationId,
        @Positive Long custodianUserId,
        @Size(max = 1000) String notes,
        @NotNull LocalDateTime occurredAt) {
}
