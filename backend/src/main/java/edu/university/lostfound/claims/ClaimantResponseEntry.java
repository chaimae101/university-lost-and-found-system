package edu.university.lostfound.claims;

import java.time.LocalDateTime;

public record ClaimantResponseEntry(
        long responseId,
        String responseText,
        LocalDateTime createdAt) {
}
