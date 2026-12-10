package edu.university.lostfound.claims;

import java.nio.file.Path;

public record ClaimEvidenceDownload(
        Path file,
        String mediaType,
        long sizeBytes) {
}
