package edu.university.lostfound.reports;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record UpdateReportRequest(
        @NotBlank @Size(max = 160) String title,
        @NotBlank @Size(max = 5000) String publicDescription,
        @NotNull @Positive Long categoryId,
        @Positive Long eventLocationId,
        @Size(max = 200) String eventLocationDescription,
        @NotNull LocalDateTime occurredAt,
        @Size(max = 4000) String privateIdentifiers,
        @Size(max = 48) String storageArrangementCode,
        @Positive Long storageLocationId,
        Boolean valuable,
        Boolean eventLocationUnknown) {

    public UpdateReportRequest(
            String title,
            String publicDescription,
            Long categoryId,
            Long eventLocationId,
            String eventLocationDescription,
            LocalDateTime occurredAt,
            String privateIdentifiers,
            String storageArrangementCode,
            Long storageLocationId,
            Boolean valuable) {
        this(title, publicDescription, categoryId, eventLocationId, eventLocationDescription,
                occurredAt, privateIdentifiers, storageArrangementCode, storageLocationId,
                valuable, false);
    }

    public UpdateReportRequest(
            String title,
            String publicDescription,
            Long categoryId,
            Long eventLocationId,
            String eventLocationDescription,
            LocalDateTime occurredAt,
            String privateIdentifiers,
            String storageArrangementCode,
            Long storageLocationId) {
        this(title, publicDescription, categoryId, eventLocationId, eventLocationDescription,
                occurredAt, privateIdentifiers, storageArrangementCode, storageLocationId, null);
    }
}
