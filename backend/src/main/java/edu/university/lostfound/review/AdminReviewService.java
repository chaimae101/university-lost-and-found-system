package edu.university.lostfound.review;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import edu.university.lostfound.auth.AuthApiException;
import edu.university.lostfound.claims.AdminClaimSummaryResponse;
import edu.university.lostfound.claims.ClaimDeclarationResponse;
import edu.university.lostfound.claims.ClaimDetailsResponse;
import edu.university.lostfound.claims.ClaimRepository;
import edu.university.lostfound.claims.ClaimService;
import edu.university.lostfound.reports.OwnedReportResponse;
import edu.university.lostfound.reports.ReportPublishCheck;
import edu.university.lostfound.reports.ReportPublishEvaluation;
import edu.university.lostfound.reports.ReportPublishValidator;
import edu.university.lostfound.reports.ReportRepository;
import edu.university.lostfound.safekeeping.SafekeepingDetailsResponse;
import edu.university.lostfound.safekeeping.SafekeepingRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Assembles the complete administrative review context for a report or claim.
 */
@Service
public class AdminReviewService {

    private static final Set<String> OPEN_CLAIM_STATUSES = Set.of(
            "PENDING", "UNDER_REVIEW", "ADDITIONAL_INFO_REQUESTED");
    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'");

    private final ReportRepository reports;
    private final ClaimRepository claims;
    private final ClaimService claimService;
    private final SafekeepingRepository safekeeping;
    private final ReviewRepository review;
    private final ReportPublishValidator publishValidator;

    public AdminReviewService(
            ReportRepository reports,
            ClaimRepository claims,
            ClaimService claimService,
            SafekeepingRepository safekeeping,
            ReviewRepository review,
            ReportPublishValidator publishValidator) {
        this.reports = reports;
        this.claims = claims;
        this.claimService = claimService;
        this.safekeeping = safekeeping;
        this.review = review;
        this.publishValidator = publishValidator;
    }

    @Transactional(readOnly = true)
    public ReportReviewContextResponse reportContext(long reportId) {
        OwnedReportResponse report = reports.findReportForModerator(reportId)
                .orElseThrow(this::reportNotFound);
        ReportRepository.ReportState state = reports.findState(reportId)
                .orElseThrow(this::reportNotFound);
        ReviewUserSummary reporter = review.findUser(state.reporterId()).orElse(null);
        ReviewRepository.ReportLabels labels = review.reportLabels(reportId).orElse(null);
        boolean found = "FOUND".equals(report.reportKind());
        SafekeepingDetailsResponse safekeepingDetails = found ? safekeepingDetails(reportId) : null;
        List<AdminClaimSummaryResponse> claims = found
                ? review.claimsForReport(reportId)
                : List.of();
        BigDecimal strongThreshold = review.strongScoreThreshold();
        List<ReviewMatchResponse> matches = review.matchesForReport(reportId).stream()
                .map(row -> new ReviewMatchResponse(
                        row.suggestionId(),
                        row.lostReportId(),
                        row.lostTitle(),
                        row.foundReportId(),
                        row.foundTitle(),
                        row.score(),
                        row.score() != null && row.score().compareTo(strongThreshold) >= 0
                                ? "STRONG"
                                : "POTENTIAL",
                        row.reviewStatus(),
                        row.currentSnapshot(),
                        row.createdAt()))
                .toList();
        ReportPublishEvaluation evaluation = publishValidator.evaluate(reportId);
        return new ReportReviewContextResponse(
                report,
                reporter,
                labels == null ? null : labels.categoryName(),
                labels == null ? null : labels.locationName(),
                review.reportStatusHistory(reportId),
                safekeepingDetails,
                claims,
                matches,
                evaluation.publishAllowed(),
                evaluation.checks(),
                evaluation.blockers(),
                evaluation.warnings());
    }

    @Transactional(readOnly = true)
    public ClaimReviewContextResponse claimContext(long claimId) {
        ClaimDetailsResponse claim = claimService.getForAdmin(claimId);
        ClaimRepository.ClaimState state = claims.findClaimState(claimId)
                .orElseThrow(this::claimNotFound);
        ReviewUserSummary claimant = review.findUser(state.claimantId()).orElse(null);
        ReportReviewContextResponse report = reportContext(state.foundReportId());
        List<AdminClaimSummaryResponse> otherClaims = report.claims().stream()
                .filter(candidate -> candidate.claimId() != claimId)
                .toList();
        boolean decisionOpen = OPEN_CLAIM_STATUSES.contains(claim.status());
        List<ReportPublishCheck> decisionChecks = new ArrayList<>();

        ClaimDeclarationResponse declaration = claim.declaration();
        boolean declared = declaration != null;
        decisionChecks.add(new ReportPublishCheck(
                "CLAIM_DECLARATION",
                "Claimant declaration",
                declared ? ReportPublishCheck.INFO : ReportPublishCheck.WARNING,
                declared,
                declared
                        ? "Declaration accepted by " + declaration.claimantDisplayName()
                                + " (signed \"" + declaration.typedSignature() + "\", version "
                                + declaration.declarationVersion() + ", "
                                + (declaration.acceptedAt() == null
                                        ? "time not recorded"
                                        : TIMESTAMP.format(declaration.acceptedAt()))
                                + ")."
                        : "No claimant declaration is stored for this claim. It was submitted before declarations were introduced."));

        boolean published = "PUBLISHED".equals(report.report().publicationStatus());
        String itemStatus = report.report().foundItemStatus();
        boolean itemAvailable = published && "AVAILABLE".equals(itemStatus);
        if (!decisionOpen) {
            decisionChecks.add(new ReportPublishCheck(
                    "ITEM_AVAILABILITY",
                    "Item availability",
                    ReportPublishCheck.INFO,
                    true,
                    "This claim is already decided. No further claim decision is available."));
        } else {
            decisionChecks.add(new ReportPublishCheck(
                    "ITEM_AVAILABILITY",
                    "Item availability",
                    ReportPublishCheck.BLOCKER,
                    itemAvailable,
                    itemAvailable
                            ? "The found item is published and available to reserve for the approved claimant."
                            : "Approving this claim requires the found item to be published and available (current item status: "
                                    + (itemStatus == null ? "unknown" : itemStatus.replace('_', ' ').toLowerCase())
                                    + ")."));
        }

        long otherOpen = otherClaims.stream()
                .filter(candidate -> OPEN_CLAIM_STATUSES.contains(candidate.status()))
                .count();
        if (!otherClaims.isEmpty()) {
            decisionChecks.add(new ReportPublishCheck(
                    "OTHER_CLAIMS",
                    "Other claims on this item",
                    ReportPublishCheck.INFO,
                    true,
                    otherClaims.size() + (otherClaims.size() == 1
                            ? " other claim is recorded for this item"
                            : " other claims are recorded for this item")
                            + (otherOpen > 0 ? " (" + otherOpen + " still open)." : ".")));
        }

        List<String> approvalBlockers = decisionOpen
                ? decisionChecks.stream()
                        .filter(check -> !check.passed()
                                && ReportPublishCheck.BLOCKER.equals(check.severity()))
                        .map(ReportPublishCheck::message)
                        .toList()
                : List.of();
        List<String> warnings = decisionChecks.stream()
                .filter(check -> !check.passed()
                        && ReportPublishCheck.WARNING.equals(check.severity()))
                .map(ReportPublishCheck::message)
                .toList();
        return new ClaimReviewContextResponse(
                claim,
                claimant,
                report,
                otherClaims,
                decisionOpen,
                decisionOpen && approvalBlockers.isEmpty(),
                List.copyOf(decisionChecks),
                approvalBlockers,
                warnings);
    }

    private SafekeepingDetailsResponse safekeepingDetails(long reportId) {
        return safekeeping.findFoundItem(reportId)
                .map(state -> new SafekeepingDetailsResponse(
                        state.reportId(),
                        state.title(),
                        state.publicationStatus(),
                        state.foundItemStatus(),
                        safekeeping.currentCustody(reportId).orElse(null),
                        safekeeping.custodyHistory(reportId),
                        safekeeping.availabilityHistory(reportId),
                        safekeeping.hasActiveClaim(reportId)))
                .orElse(null);
    }

    private AuthApiException reportNotFound() {
        return new AuthApiException(HttpStatus.NOT_FOUND, "REPORT_NOT_FOUND", "Report was not found.");
    }

    private AuthApiException claimNotFound() {
        return new AuthApiException(HttpStatus.NOT_FOUND, "CLAIM_NOT_FOUND", "Claim was not found.");
    }
}
