package edu.university.lostfound.analytics;

public record CategoryReportCountResponse(
        long categoryId,
        String categoryCode,
        String categoryName,
        long lostReports,
        long foundReports,
        long totalReports) {
}
