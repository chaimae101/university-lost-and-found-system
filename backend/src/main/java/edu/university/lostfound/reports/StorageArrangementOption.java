package edu.university.lostfound.reports;

public record StorageArrangementOption(
        long arrangementId,
        String code,
        String displayName,
        String instructions,
        boolean requiresCustodian,
        boolean reporterMayBeCustodian,
        boolean requiresStorageLocation) {
}
