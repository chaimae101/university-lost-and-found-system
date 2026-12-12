package edu.university.lostfound.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AccountStatusRequest(
        @NotBlank @Pattern(regexp = "ACTIVE|SUSPENDED") String status,
        @NotBlank @Size(max = 500) String reason) {
}
