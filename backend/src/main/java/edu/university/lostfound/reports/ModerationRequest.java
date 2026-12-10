package edu.university.lostfound.reports;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ModerationRequest(
        @NotBlank @Size(max = 24) String status,
        @Size(max = 1000) String reason) {
}
