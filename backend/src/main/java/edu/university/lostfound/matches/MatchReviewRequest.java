package edu.university.lostfound.matches;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record MatchReviewRequest(
        @NotNull MatchReviewStatus status,
        @NotBlank @Size(max = 1000) String reason) {
}
