package edu.university.lostfound.reports;

import java.util.List;

public record ReportPublishEvaluation(
        List<ReportPublishCheck> checks,
        List<String> blockers,
        List<String> warnings) {

    public boolean publishAllowed() {
        return blockers.isEmpty();
    }
}
