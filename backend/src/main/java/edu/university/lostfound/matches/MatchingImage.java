package edu.university.lostfound.matches;

import edu.university.lostfound.reports.ReportImageOrigin;

/**
 * One stored image row considered by matching. Only genuine user uploads may
 * contribute visual evidence.
 */
public record MatchingImage(String objectKey, String sha256Hex, ReportImageOrigin origin) {

    public boolean isUserUpload() {
        return origin == ReportImageOrigin.USER_UPLOAD;
    }
}
