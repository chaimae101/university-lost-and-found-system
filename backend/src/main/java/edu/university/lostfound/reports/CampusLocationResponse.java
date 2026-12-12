package edu.university.lostfound.reports;

public record CampusLocationResponse(
        long locationId,
        String code,
        String displayName,
        String buildingName,
        String verificationStatus,
        String notes,
        boolean active) {
}
