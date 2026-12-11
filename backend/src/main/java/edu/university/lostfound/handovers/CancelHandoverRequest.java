package edu.university.lostfound.handovers;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CancelHandoverRequest(
        @NotBlank @Size(max = 1000) String reason) {
}
