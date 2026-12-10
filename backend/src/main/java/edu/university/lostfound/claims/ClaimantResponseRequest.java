package edu.university.lostfound.claims;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ClaimantResponseRequest(
        @NotBlank @Size(min = 10, max = 4000) String responseText) {
}
