package edu.university.lostfound.reports;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record FoundReportRequest(
        @NotBlank @Size(max = 160) String title,
        @NotBlank @Size(max = 5000) String publicDescription,
        @NotNull @Positive Long categoryId,
        @Positive Long eventLocationId,
        @NotBlank @Size(max = 200) String eventLocationDescription,
        @NotNull LocalDateTime occurredAt,
        @NotBlank @Size(max = 48) String storageArrangementCode,
        @Positive Long storageLocationId,
        @Size(max = 4000) String privateIdentifiers) {
}
