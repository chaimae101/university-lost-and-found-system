package edu.university.lostfound.claims;

import java.time.LocalDateTime;
import java.util.List;

public record ClaimDetailsResponse(
        long claimId,
        long foundReportId,
        String reportTitle,
        long claimantId,
        String claimantDisplayName,
        String status,
        String privateSubmission,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<ClaimStatusHistoryResponse> statusHistory,
        List<ClaimantResponseEntry> claimantResponses,
        List<ClaimEvidenceResponse> evidence,
        ClaimDeclarationResponse declaration) {
}
