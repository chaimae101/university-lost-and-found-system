package edu.university.lostfound.reports;

public record StorageLocationResponse(
        long storageLocationId,
        String code,
        String displayName,
        Long campusLocationId,
        boolean active) {
}
