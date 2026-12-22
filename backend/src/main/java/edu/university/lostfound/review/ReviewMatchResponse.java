package edu.university.lostfound.review;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ReviewMatchResponse(
        long suggestionId,
        long lostReportId,
        String lostTitle,
        long foundReportId,
        String foundTitle,
        BigDecimal score,
        String strength,
        String reviewStatus,
        boolean currentSnapshot,
        LocalDateTime createdAt) {
}
