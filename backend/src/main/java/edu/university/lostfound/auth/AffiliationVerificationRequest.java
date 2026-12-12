package edu.university.lostfound.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AffiliationVerificationRequest(
        @NotBlank @Pattern(regexp = "UNVERIFIED|PENDING|VERIFIED|REJECTED") String status,
        @Size(max = 500) String note) {
}
