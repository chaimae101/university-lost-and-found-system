package edu.university.lostfound.handovers;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CompleteHandoverRequest(
        @NotNull LocalDateTime completedAt,
        @NotBlank @Size(max = 1000) String completionNotes) {
}
