package edu.university.lostfound.reports;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LocationRequest(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{1,63}") String code,
        @NotBlank @Size(max = 120) String displayName,
        @Size(max = 120) String buildingName,
        Boolean active) {
}
