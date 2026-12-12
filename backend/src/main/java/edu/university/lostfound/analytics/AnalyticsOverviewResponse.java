package edu.university.lostfound.analytics;

public record AnalyticsOverviewResponse(
        long totalUsers,
        long publishedReports,
        long lostReports,
        long foundReports,
        long openClaims,
        long pendingClaims,
        long approvedClaims,
        long rejectedClaims,
        long scheduledHandovers,
        long completedHandovers,
        long availableFoundItems,
        long returnedFoundItems,
        long recoveredLostItems,
        double recoveryRatePercent,
        Double averageRecoveryDays) {
}
