package edu.university.lostfound.matches;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AdminMatchSummaryResponse(
        long suggestionId,
        long lostReportId,
        String lostTitle,
        long foundReportId,
        String foundTitle,
        BigDecimal score,
        String strength,
        String reviewStatus,
        LocalDateTime createdAt) {
}
