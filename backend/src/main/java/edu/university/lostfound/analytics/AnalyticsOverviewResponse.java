package edu.university.lostfound.analytics;

public record AnalyticsOverviewResponse(
        long totalUsers,
        long publishedReports,
        long lostReports,
        long foundReports,
        long openClaims,
        long approvedClaims,
        long scheduledHandovers,
        long completedHandovers,
        long availableFoundItems,
        long returnedFoundItems) {
}
