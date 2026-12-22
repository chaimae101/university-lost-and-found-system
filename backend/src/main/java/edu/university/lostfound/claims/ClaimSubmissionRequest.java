package edu.university.lostfound.claims;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ClaimSubmissionRequest(
        @NotNull @Positive Long foundReportId,
        @NotBlank @Size(min = 20, max = 4000) String privateSubmission,
        @NotNull Boolean declarationAccepted,
        @NotBlank @Size(max = 160) String typedSignature) {
}
