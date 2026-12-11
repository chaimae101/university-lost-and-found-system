package edu.university.lostfound.matches;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record AdminMatchDetailsResponse(
        long suggestionId,
        MatchReportPreview lostReport,
        MatchReportPreview foundReport,
        String algorithmVersion,
        BigDecimal score,
        String strength,
        String reviewStatus,
        LocalDateTime createdAt,
        List<MatchFactorResponse> factors,
        List<MatchReviewHistoryResponse> reviewHistory) {
}
