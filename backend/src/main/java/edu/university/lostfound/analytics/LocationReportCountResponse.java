package edu.university.lostfound.analytics;

public record LocationReportCountResponse(
        Long locationId,
        String locationCode,
        String locationName,
        long reportCount) {
}
