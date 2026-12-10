package edu.university.lostfound.reports;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CategoryRequest(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{1,47}") String code,
        @NotBlank @Size(max = 100) String displayName,
        Boolean active) {
}
