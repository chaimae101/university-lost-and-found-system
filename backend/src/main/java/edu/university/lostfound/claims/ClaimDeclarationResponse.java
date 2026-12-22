package edu.university.lostfound.claims;

import java.time.LocalDateTime;

public record ClaimDeclarationResponse(
        long declarationId,
        long claimId,
        long claimantId,
        String claimantDisplayName,
        String declarationVersion,
        String declarationText,
        String typedSignature,
        LocalDateTime acceptedAt) {
}
