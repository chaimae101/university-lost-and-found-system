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
        @Size(max = 200) String eventLocationDescription,
        @NotNull LocalDateTime occurredAt,
        @NotBlank @Size(max = 48) String storageArrangementCode,
        @Positive Long storageLocationId,
        @Size(max = 4000) String privateIdentifiers,
        Boolean valuable,
        Boolean eventLocationUnknown) {

    public FoundReportRequest(
            String title,
            String publicDescription,
            Long categoryId,
            Long eventLocationId,
            String eventLocationDescription,
            LocalDateTime occurredAt,
            String storageArrangementCode,
            Long storageLocationId,
            String privateIdentifiers,
            Boolean valuable) {
        this(title, publicDescription, categoryId, eventLocationId, eventLocationDescription,
                occurredAt, storageArrangementCode, storageLocationId, privateIdentifiers,
                valuable, false);
    }

    public FoundReportRequest(
            String title,
            String publicDescription,
            Long categoryId,
            Long eventLocationId,
            String eventLocationDescription,
            LocalDateTime occurredAt,
            String storageArrangementCode,
            Long storageLocationId,
            String privateIdentifiers) {
        this(title, publicDescription, categoryId, eventLocationId, eventLocationDescription,
                occurredAt, storageArrangementCode, storageLocationId, privateIdentifiers, false);
    }
}
