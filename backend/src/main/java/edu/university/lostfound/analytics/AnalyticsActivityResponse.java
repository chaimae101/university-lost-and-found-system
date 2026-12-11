package edu.university.lostfound.analytics;

import java.time.LocalDate;

public record AnalyticsActivityResponse(
        LocalDate date,
        long reportsCreated,
        long claimsSubmitted,
        long handoversCompleted,
        long matchesCreated) {
}
