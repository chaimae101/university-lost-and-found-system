package edu.university.lostfound.claims;

import java.time.LocalDateTime;

public record ClaimEvidenceResponse(
        long evidenceId,
        String mediaType,
        long sizeBytes,
        LocalDateTime uploadedAt) {
}
