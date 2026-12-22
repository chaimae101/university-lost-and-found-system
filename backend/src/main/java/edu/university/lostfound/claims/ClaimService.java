package edu.university.lostfound.claims;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import edu.university.lostfound.auth.AuthApiException;
import edu.university.lostfound.matches.MatchingRecomputeScheduler;
import edu.university.lostfound.notifications.NotificationService;
import edu.university.lostfound.reports.ReportPage;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ClaimService {

    private static final Set<String> ACTIVE_EVIDENCE_STATUSES =
            Set.of("PENDING", "ADDITIONAL_INFO_REQUESTED");
    private static final Set<String> ADMIN_REVIEW_STATUSES =
            Set.of("PENDING", "UNDER_REVIEW", "ADDITIONAL_INFO_REQUESTED");
    private static final Set<String> CLAIM_STATUSES =
            Set.of(
                    "PENDING",
                    "UNDER_REVIEW",
                    "ADDITIONAL_INFO_REQUESTED",
                    "APPROVED",
                    "REJECTED",
                    "CANCELLED");
    private static final int MAX_EVIDENCE_FILES_PER_CLAIM = 5;

    private final ClaimRepository claims;
    private final ClaimEvidenceStorage evidenceStorage;
    private final MatchingRecomputeScheduler matchingRecompute;
    private final NotificationService notifications;
    private final ClaimDeclarationCatalog declarations;

    public ClaimService(
            ClaimRepository claims,
            ClaimEvidenceStorage evidenceStorage,
            MatchingRecomputeScheduler matchingRecompute,
            NotificationService notifications,
            ClaimDeclarationCatalog declarations) {
        this.claims = claims;
        this.evidenceStorage = evidenceStorage;
        this.matchingRecompute = matchingRecompute;
        this.notifications = notifications;
        this.declarations = declarations;
    }

    public ClaimDeclarationTemplateResponse currentDeclaration() {
        return declarations.current();
    }

    @Transactional
    public ClaimDetailsResponse submit(long claimantId, ClaimSubmissionRequest request) {
        ClaimRepository.FoundReportState report = claims.lockFoundReport(request.foundReportId())
                .orElseThrow(this::reportNotFound);
        if (report.reporterId() == claimantId) {
            throw conflict("OWN_REPORT_CANNOT_BE_CLAIMED", "You cannot claim a found item that you reported.");
        }
        if (!"PUBLISHED".equals(report.publicationStatus())
                || !"AVAILABLE".equals(report.foundItemStatus())) {
            throw conflict("ITEM_NOT_CLAIMABLE", "This found item is not currently available to claim.");
        }
        if (!Boolean.TRUE.equals(request.declarationAccepted())) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "CLAIM_DECLARATION_REQUIRED",
                    "Accept the claimant declaration before submitting a claim.");
        }
        String typedSignature = normalizeName(request.typedSignature());
        if (typedSignature == null) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "CLAIM_SIGNATURE_REQUIRED",
                    "Type your full name to sign the claimant declaration.");
        }
        String displayName = claims.findUserDisplayName(claimantId)
                .map(ClaimService::normalizeName)
                .orElse(null);
        if (displayName == null || !displayName.equalsIgnoreCase(typedSignature)) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "CLAIM_SIGNATURE_MISMATCH",
                    "Type your full name exactly as it appears on your account to sign the declaration.");
        }

        final long claimId;
        try {
            claimId = claims.createClaim(
                    report.reportId(),
                    claimantId,
                    request.privateSubmission().trim());
        } catch (DuplicateKeyException exception) {
            throw conflict(
                    "DUPLICATE_ACTIVE_CLAIM",
                    "You already have an active claim for this found item.");
        }
        claims.createDeclaration(
                claimId,
                claimantId,
                ClaimDeclarationCatalog.VERSION,
                declarations.text(),
                typedSignature);
        claims.recordStatusHistory(claimId, null, "PENDING", claimantId, "Claim submitted");
        claims.audit(claimantId, "CLAIM_SUBMITTED", claimId, "Claim submitted for review");
        claims.audit(
                claimantId,
                "CLAIM_DECLARATION_ACCEPTED",
                claimId,
                "Claimant declaration " + ClaimDeclarationCatalog.VERSION + " accepted");
        notifications.claimSubmitted(claimantId, claimId, report.title());
        return details(claimId);
    }

    private static String normalizeName(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim().replaceAll("\\s+", " ");
        return normalized.isEmpty() ? null : normalized;
    }

    @Transactional(readOnly = true)
    public ReportPage<ClaimSummaryResponse> listMine(long claimantId, String status, int page, int size) {
        validatePage(page, size);
        String normalizedStatus = normalizeFilterStatus(status);
        long total = claims.countForClaimant(claimantId, normalizedStatus);
        return new ReportPage<>(
                claims.listForClaimant(claimantId, normalizedStatus, size, (long) page * size),
                page,
                size,
                total,
                pages(total, size));
    }

    @Transactional(readOnly = true)
    public ClaimDetailsResponse getMine(long claimId, long claimantId) {
        ClaimRepository.ClaimState state = claims.findClaimState(claimId).orElseThrow(this::claimNotFound);
        if (state.claimantId() != claimantId) {
            throw claimNotFound();
        }
        return details(claimId);
    }

    @Transactional
    public ClaimDetailsResponse cancelMine(long claimId, long claimantId) {
        ClaimRepository.ClaimState state = claims.lockClaim(claimId).orElseThrow(this::claimNotFound);
        if (state.claimantId() != claimantId) {
            throw claimNotFound();
        }
        if (!Set.of("PENDING", "ADDITIONAL_INFO_REQUESTED").contains(state.status())) {
            throw conflict("CLAIM_NOT_CANCELLABLE", "You can no longer cancel this claim.");
        }
        changeStatus(state, "CANCELLED", claimantId, "Claim canceled by claimant");
        claims.audit(claimantId, "CLAIM_CANCELLED", claimId, "Claim canceled by claimant");
        return details(claimId);
    }

    @Transactional
    public ClaimDetailsResponse respond(long claimId, long claimantId, ClaimantResponseRequest request) {
        ClaimRepository.ClaimState state = claims.lockClaim(claimId).orElseThrow(this::claimNotFound);
        if (state.claimantId() != claimantId) {
            throw claimNotFound();
        }
        if (!"ADDITIONAL_INFO_REQUESTED".equals(state.status())) {
            throw conflict(
                    "CLAIM_RESPONSE_NOT_REQUESTED",
                    "A response can be added only after an administrator requests more information.");
        }
        claims.addClaimantResponse(claimId, claimantId, request.responseText().trim());
        changeStatus(state, "PENDING", claimantId, "Additional information submitted by claimant");
        claims.audit(claimantId, "CLAIM_INFORMATION_SUBMITTED", claimId, "Claimant supplied requested information");
        return details(claimId);
    }

    @Transactional(readOnly = true)
    public ReportPage<AdminClaimSummaryResponse> listForAdmin(String status, int page, int size) {
        validatePage(page, size);
        String normalizedStatus = normalizeFilterStatus(status);
        long total = claims.countForAdmin(normalizedStatus);
        return new ReportPage<>(
                claims.listForAdmin(normalizedStatus, size, (long) page * size),
                page,
                size,
                total,
                pages(total, size));
    }

    @Transactional(readOnly = true)
    public ClaimDetailsResponse getForAdmin(long claimId) {
        if (claims.findClaimState(claimId).isEmpty()) {
            throw claimNotFound();
        }
        return details(claimId);
    }

    @Transactional
    public ClaimDetailsResponse decide(long claimId, long reviewerId, ClaimDecisionRequest request) {
        ClaimRepository.ClaimState state = claims.lockClaim(claimId).orElseThrow(this::claimNotFound);
        if (state.claimantId() == reviewerId || state.reportOwnerId() == reviewerId) {
            throw new AuthApiException(
                    HttpStatus.FORBIDDEN,
                    "CLAIM_REVIEW_CONFLICT",
                    "A claimant or found-report owner cannot review this claim.");
        }
        if (request.status() == null) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "CLAIM_STATUS_REQUIRED",
                    "Select a claim status.");
        }
        String target = request.status().name();
        if (!ADMIN_REVIEW_STATUSES.contains(state.status()) || !allowedTransition(state.status(), target)) {
            throw conflict("INVALID_CLAIM_TRANSITION", "That claim status transition is not allowed.");
        }

        String reason = request.decisionReason() == null ? null : request.decisionReason().trim();
        if (reason != null && reason.isBlank()) {
            reason = null;
        }
        if (Set.of("ADDITIONAL_INFO_REQUESTED", "APPROVED", "REJECTED").contains(target)
                && reason == null) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "CLAIM_DECISION_REASON_REQUIRED",
                    "A reason is required for this decision.");
        }

        if ("APPROVED".equals(target)) {
            ClaimRepository.FoundReportState report = claims.lockFoundReport(state.foundReportId())
                    .orElseThrow(this::reportNotFound);
            if (!"PUBLISHED".equals(report.publicationStatus())
                    || !"AVAILABLE".equals(report.foundItemStatus())) {
                throw conflict(
                        "ITEM_NOT_AVAILABLE_FOR_APPROVAL",
                        "The found item is no longer available for approval.");
            }
        }

        changeStatus(state, target, reviewerId, reason);
        if ("APPROVED".equals(target)) {
            if (!claims.changeFoundItemStatus(
                    state.foundReportId(),
                    "AVAILABLE",
                    "RESERVED_FOR_COLLECTION")) {
                throw conflict(
                        "ITEM_STATUS_CHANGED",
                        "The found item's availability changed; refresh and review again.");
            }
            claims.recordItemStateHistory(
                    state.foundReportId(),
                    "AVAILABLE",
                    "RESERVED_FOR_COLLECTION",
                    reviewerId,
                    "Claim approved");
            matchingRecompute.recomputeAfterCommit(state.foundReportId());
        }
        claims.audit(reviewerId, "CLAIM_REVIEWED", claimId, "Claim status changed to " + target);
        ClaimDetailsResponse updated = details(claimId);
        notifications.claimStatusChanged(
                state.claimantId(),
                claimId,
                updated.reportTitle(),
                target,
                reason);
        return updated;
    }

    @Transactional
    public ClaimEvidenceResponse addEvidence(long claimId, long claimantId, MultipartFile upload) {
        ClaimRepository.ClaimState state = claims.lockClaim(claimId).orElseThrow(this::claimNotFound);
        if (state.claimantId() != claimantId) {
            throw claimNotFound();
        }
        if (!ACTIVE_EVIDENCE_STATUSES.contains(state.status())) {
            throw conflict("CLAIM_EVIDENCE_LOCKED", "Evidence can no longer be added to this claim.");
        }
        if (claims.evidenceCount(claimId) >= MAX_EVIDENCE_FILES_PER_CLAIM) {
            throw new AuthApiException(
                    HttpStatus.CONFLICT,
                    "EVIDENCE_LIMIT_REACHED",
                    "A claim can contain no more than five evidence files.");
        }

        ClaimEvidenceStorage.StoredFile stored = evidenceStorage.store(upload);
        try {
            long evidenceId = claims.createEvidence(
                    claimId,
                    claimantId,
                    stored.objectKey(),
                    stored.mediaType(),
                    stored.sizeBytes(),
                    stored.sha256Hex());
            registerRollbackCleanup(stored.objectKey());
            claims.audit(claimantId, "CLAIM_EVIDENCE_ADDED", claimId, "Private evidence added to claim");
            return claims.evidence(claimId).stream()
                    .filter(item -> item.evidenceId() == evidenceId)
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("Saved evidence metadata could not be reloaded."));
        } catch (RuntimeException exception) {
            evidenceStorage.delete(stored.objectKey());
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public ClaimEvidenceDownload downloadOwnEvidence(
            long claimId,
            long evidenceId,
            long claimantId) {
        ClaimRepository.ClaimState state = claims.findClaimState(claimId).orElseThrow(this::claimNotFound);
        if (state.claimantId() != claimantId) {
            throw claimNotFound();
        }
        return evidenceDownload(claimId, evidenceId);
    }

    @Transactional(readOnly = true)
    public ClaimEvidenceDownload downloadAdminEvidence(long claimId, long evidenceId) {
        if (claims.findClaimState(claimId).isEmpty()) {
            throw claimNotFound();
        }
        return evidenceDownload(claimId, evidenceId);
    }

    private ClaimEvidenceDownload evidenceDownload(long claimId, long evidenceId) {
        ClaimRepository.StoredClaimEvidence evidence = claims.findEvidence(claimId, evidenceId)
                .orElseThrow(this::evidenceNotFound);
        return new ClaimEvidenceDownload(
                evidenceStorage.existingFile(evidence.objectKey()),
                evidence.mediaType(),
                evidence.sizeBytes());
    }

    private ClaimDetailsResponse details(long claimId) {
        ClaimRepository.ClaimDetailsRow row = claims.findDetails(claimId).orElseThrow(this::claimNotFound);
        return new ClaimDetailsResponse(
                row.claimId(),
                row.foundReportId(),
                row.reportTitle(),
                row.claimantId(),
                row.claimantDisplayName(),
                row.status(),
                row.privateSubmission(),
                row.createdAt(),
                row.updatedAt(),
                claims.statusHistory(claimId),
                claims.claimantResponses(claimId),
                claims.evidence(claimId),
                claims.findDeclaration(claimId).orElse(null));
    }

    private void changeStatus(
            ClaimRepository.ClaimState state,
            String nextStatus,
            long actorId,
            String reason) {
        if (!claims.changeClaimStatus(state.claimId(), state.status(), nextStatus)) {
            throw conflict("CLAIM_STATUS_CHANGED", "This claim changed while the request was being processed.");
        }
        claims.recordStatusHistory(state.claimId(), state.status(), nextStatus, actorId, reason);
    }

    private boolean allowedTransition(String from, String to) {
        return switch (from) {
            case "PENDING" -> Set.of(
                    "UNDER_REVIEW",
                    "ADDITIONAL_INFO_REQUESTED",
                    "APPROVED",
                    "REJECTED").contains(to);
            case "UNDER_REVIEW" -> Set.of(
                    "ADDITIONAL_INFO_REQUESTED",
                    "APPROVED",
                    "REJECTED").contains(to);
            case "ADDITIONAL_INFO_REQUESTED" -> Set.of(
                    "UNDER_REVIEW",
                    "APPROVED",
                    "REJECTED").contains(to);
            default -> false;
        };
    }

    private String normalizeFilterStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String normalized = status.trim().toUpperCase();
        if (!CLAIM_STATUSES.contains(normalized)) {
            throw new AuthApiException(HttpStatus.BAD_REQUEST, "INVALID_CLAIM_STATUS", "Claim status is invalid.");
        }
        return normalized;
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PAGE",
                    "Page must be zero or greater and page size must be between 1 and 50.");
        }
    }

    private int pages(long total, int size) {
        return total == 0 ? 0 : (int) ((total + size - 1) / size);
    }

    private AuthApiException claimNotFound() {
        return new AuthApiException(HttpStatus.NOT_FOUND, "CLAIM_NOT_FOUND", "Claim was not found.");
    }

    private AuthApiException reportNotFound() {
        return new AuthApiException(HttpStatus.NOT_FOUND, "FOUND_REPORT_NOT_FOUND", "Found report was not found.");
    }

    private AuthApiException evidenceNotFound() {
        return new AuthApiException(HttpStatus.NOT_FOUND, "EVIDENCE_NOT_FOUND", "Evidence was not found.");
    }

    private AuthApiException conflict(String code, String message) {
        return new AuthApiException(HttpStatus.CONFLICT, code, message);
    }

    private void registerRollbackCleanup(String objectKey) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            evidenceStorage.delete(objectKey);
            throw new IllegalStateException("Evidence storage requires an active transaction.");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    evidenceStorage.delete(objectKey);
                }
            }
        });
    }
}
