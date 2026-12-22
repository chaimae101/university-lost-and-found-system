package edu.university.lostfound.reports;

public record ReportPublishCheck(
        String code,
        String label,
        String severity,
        boolean passed,
        String message) {

    public static final String BLOCKER = "BLOCKER";
    public static final String WARNING = "WARNING";
    public static final String INFO = "INFO";
}
