package edu.university.lostfound.safekeeping;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SafekeepingSettingsRequest(
        @NotBlank @Size(max = 1000) String valuableGuidance,
        @NotBlank @Size(max = 1000) String contactInstructions) {
}
