package edu.university.lostfound.handovers;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateHandoverRequest(
        @NotNull @Positive Long claimId,
        @NotNull LocalDateTime scheduledAt,
        @Size(max = 1000) String collectionInstructions) {
}
