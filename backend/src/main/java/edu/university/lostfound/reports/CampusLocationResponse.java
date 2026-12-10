package edu.university.lostfound.reports;

public record CampusLocationResponse(
        long locationId,
        String code,
        String displayName,
        String buildingName,
        boolean active) {
}
