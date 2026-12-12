package edu.university.lostfound.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 120) String displayName,
        @NotBlank @Size(min = 12, max = 72) String password,
        @Size(max = 64) String universityId,
        @Pattern(regexp = "STUDENT|TEACHER|STAFF|OTHER") String affiliationType,
        @Size(max = 160) String department) {

    public RegisterRequest(String email, String displayName, String password) {
        this(email, displayName, password, null, null, null);
    }
}
