package edu.university.lostfound.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @NotBlank @Size(max = 120) String displayName,
        @Size(max = 64) String universityId,
        @Pattern(regexp = "STUDENT|TEACHER|STAFF|OTHER") String affiliationType,
        @Size(max = 160) String department) {

    public UpdateProfileRequest(String displayName) {
        this(displayName, null, null, null);
    }
}
