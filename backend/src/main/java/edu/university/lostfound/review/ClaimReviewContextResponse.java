package edu.university.lostfound.review;

import java.util.List;

import edu.university.lostfound.claims.AdminClaimSummaryResponse;
import edu.university.lostfound.claims.ClaimDetailsResponse;
import edu.university.lostfound.reports.ReportPublishCheck;

public record ClaimReviewContextResponse(
        ClaimDetailsResponse claim,
        ReviewUserSummary claimant,
        ReportReviewContextResponse report,
        List<AdminClaimSummaryResponse> otherClaims,
        boolean decisionOpen,
        boolean approvalAllowed,
        List<ReportPublishCheck> decisionChecks,
        List<String> approvalBlockers,
        List<String> warnings) {
}
