package edu.university.lostfound.matches;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record UserMatchResponse(
        long suggestionId,
        long ownReportId,
        MatchReportPreview otherReport,
        BigDecimal score,
        String strength,
        String reviewStatus,
        LocalDateTime createdAt,
        List<MatchFactorResponse> factors) {
}
