package edu.university.lostfound.review;

import java.util.List;

import edu.university.lostfound.claims.AdminClaimSummaryResponse;
import edu.university.lostfound.reports.OwnedReportResponse;
import edu.university.lostfound.reports.ReportPublishCheck;
import edu.university.lostfound.safekeeping.SafekeepingDetailsResponse;

public record ReportReviewContextResponse(
        OwnedReportResponse report,
        ReviewUserSummary reporter,
        String categoryName,
        String locationName,
        List<ReportStatusHistoryResponse> statusHistory,
        SafekeepingDetailsResponse safekeeping,
        List<AdminClaimSummaryResponse> claims,
        List<ReviewMatchResponse> matches,
        boolean publishAllowed,
        List<ReportPublishCheck> publishChecks,
        List<String> blockers,
        List<String> warnings) {
}
