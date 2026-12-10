package edu.university.lostfound.safekeeping;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record FoundAvailabilityRequest(
        @NotNull FoundItemStatus status,
        @Size(max = 500) String reason) {
}
