package edu.university.lostfound.handovers;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import edu.university.lostfound.auth.AuthApiException;
import edu.university.lostfound.matches.MatchingRecomputeScheduler;
import edu.university.lostfound.notifications.NotificationService;
import edu.university.lostfound.reports.ReportPage;
import edu.university.lostfound.safekeeping.CustodyEventResponse;
import edu.university.lostfound.safekeeping.SafekeepingRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HandoverService {

    private static final Set<String> OUTCOMES = Set.of("SCHEDULED", "CANCELLED", "COMPLETED");
    private final HandoverRepository handovers;
    private final SafekeepingRepository safekeeping;
    private final MatchingRecomputeScheduler matchingRecompute;
    private final NotificationService notifications;

    public HandoverService(
            HandoverRepository handovers,
            SafekeepingRepository safekeeping,
            MatchingRecomputeScheduler matchingRecompute,
            NotificationService notifications) {
        this.handovers = handovers;
        this.safekeeping = safekeeping;
        this.matchingRecompute = matchingRecompute;
        this.notifications = notifications;
    }

    @Transactional
    public HandoverDetailsResponse create(long administratorId, CreateHandoverRequest request) {
        HandoverRepository.ClaimForHandover claim =
                handovers.lockClaim(request.claimId()).orElseThrow(this::notFound);
        ensureNotSelfInitiated(claim, administratorId);
        if (!"APPROVED".equals(claim.claimStatus())) {
            throw conflict("CLAIM_NOT_APPROVED", "Only an approved claim can be scheduled for collection.");
        }
        ensureCollectable(claim);
        if (handovers.hasScheduledHandover(claim.foundReportId())) {
            throw conflict("HANDOVER_ALREADY_SCHEDULED", "A collection is already scheduled for this item.");
        }
        if (handovers.hasCompletedHandover(claim.foundReportId())) {
            throw conflict("HANDOVER_ALREADY_COMPLETED", "This item has already been physically returned.");
        }
        LocalDateTime scheduledAt = request.scheduledAt();
        if (!scheduledAt.isAfter(LocalDateTime.now(ZoneOffset.UTC))) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_HANDOVER_TIME",
                    "The scheduled collection time must be in the future.");
        }
        if (safekeeping.currentCustody(claim.foundReportId()).isEmpty()) {
            throw conflict("CUSTODY_HISTORY_MISSING", "The found item has no safekeeping history.");
        }

        final long handoverId;
        try {
            handoverId = handovers.create(
                    claim,
                    administratorId,
                    scheduledAt,
                    normalizeOptional(request.collectionInstructions()));
        } catch (DuplicateKeyException duplicate) {
            throw conflict("HANDOVER_ALREADY_SCHEDULED", "A collection is already scheduled for this item.");
        }
        handovers.addStatusHistory(
                handoverId,
                null,
                "SCHEDULED",
                administratorId,
                "Collection scheduled");
        handovers.audit(administratorId, "HANDOVER_SCHEDULED", handoverId, "Collection handover scheduled");
        notifications.handoverScheduled(
                claim.claimantId(),
                handoverId,
                claim.foundReportId(),
                claim.reportTitle(),
                scheduledAt);
        return details(handoverId);
    }

    @Transactional
    public HandoverDetailsResponse cancel(
            long handoverId,
            long administratorId,
            CancelHandoverRequest request) {
        HandoverRepository.HandoverState state = handovers.lockHandover(handoverId).orElseThrow(this::notFound);
        ensureNotSelfInitiated(state, administratorId);
        if (!"SCHEDULED".equals(state.outcome())) {
            throw conflict("HANDOVER_NOT_CANCELLABLE", "Only a scheduled handover can be cancelled.");
        }
        String reason = request.reason().trim();
        if (!handovers.changeToCancelled(handoverId)) {
            throw conflict("HANDOVER_STATUS_CHANGED", "The handover changed; refresh and try again.");
        }
        handovers.addStatusHistory(handoverId, "SCHEDULED", "CANCELLED", administratorId, reason);
        handovers.audit(administratorId, "HANDOVER_CANCELLED", handoverId, "Scheduled collection cancelled");
        notifications.handoverCancelled(
                state.claimantId(),
                handoverId,
                state.foundReportId(),
                state.reportTitle(),
                reason);
        // Cancellation ends only the appointment. The approved claim keeps the item reserved.
        return details(handoverId);
    }

    @Transactional
    public HandoverDetailsResponse complete(
            long handoverId,
            long administratorId,
            CompleteHandoverRequest request) {
        HandoverRepository.HandoverState state = handovers.lockHandover(handoverId).orElseThrow(this::notFound);
        ensureNotSelfInitiated(state, administratorId);
        if (!"SCHEDULED".equals(state.outcome())) {
            throw conflict("HANDOVER_NOT_SCHEDULED", "Only a scheduled handover can be completed.");
        }
        if (!"APPROVED".equals(state.claimStatus())) {
            throw conflict("CLAIM_NOT_APPROVED", "The handover claim is no longer approved.");
        }
        if (!"PUBLISHED".equals(state.publicationStatus())
                || !"RESERVED_FOR_COLLECTION".equals(state.foundItemStatus())) {
            throw conflict(
                    "ITEM_NOT_RESERVED",
                    "The item must remain published and reserved for this claimant.");
        }
        LocalDateTime completedAt = request.completedAt();
        if (completedAt.isAfter(LocalDateTime.now(ZoneOffset.UTC))
                || completedAt.isBefore(state.createdAt())) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_HANDOVER_TIME",
                    "The completion time cannot be before this handover was created or after the present.");
        }
        CustodyEventResponse latestCustody = safekeeping.currentCustody(state.foundReportId())
                .orElseThrow(() -> conflict("CUSTODY_HISTORY_MISSING", "The found item has no safekeeping history."));
        if (completedAt.isBefore(latestCustody.occurredAt())) {
            throw conflict(
                    "HANDOVER_TIME_PRECEDES_CUSTODY",
                    "The collection time cannot precede the latest custody event.");
        }

        Long arrangementId = handovers.latestArrangementId(state.foundReportId());
        if (arrangementId == null) {
            throw conflict("CUSTODY_HISTORY_MISSING", "The found item has no safekeeping history.");
        }
        String notes = request.completionNotes().trim();
        try {
            if (!handovers.changeToCompleted(handoverId, completedAt, notes)) {
                throw conflict("HANDOVER_STATUS_CHANGED", "The handover changed; refresh and try again.");
            }
        } catch (DuplicateKeyException duplicate) {
            throw conflict("HANDOVER_ALREADY_COMPLETED", "This item already has a completed handover.");
        }

        if (!handovers.changeFoundItemStatus(
                state.foundReportId(),
                "RESERVED_FOR_COLLECTION",
                "RETURNED")) {
            throw conflict("ITEM_STATUS_CHANGED", "The item's status changed; refresh and review again.");
        }
        handovers.addItemStateHistory(
                state.foundReportId(),
                "RESERVED_FOR_COLLECTION",
                "RETURNED",
                administratorId,
                "Physical handover completed");
        handovers.recordCollectedCustody(
                state.foundReportId(),
                arrangementId,
                state.claimantId(),
                administratorId,
                notes,
                completedAt);
        handovers.addStatusHistory(handoverId, "SCHEDULED", "COMPLETED", administratorId, notes);
        handovers.audit(administratorId, "HANDOVER_COMPLETED", handoverId, "Physical collection confirmed");
        notifications.handoverCompleted(
                state.claimantId(),
                handoverId,
                state.foundReportId(),
                state.reportTitle());
        matchingRecompute.recomputeAfterCommit(state.foundReportId());
        return details(handoverId);
    }

    @Transactional(readOnly = true)
    public ReportPage<HandoverSummaryResponse> listMine(
            long claimantId,
            String outcome,
            int page,
            int size) {
        validatePage(page, size);
        String status = normalizeOutcome(outcome);
        long total = handovers.countForClaimant(claimantId, status);
        return page(
                handovers.listForClaimant(claimantId, status, size, (long) page * size),
                page,
                size,
                total);
    }

    @Transactional(readOnly = true)
    public HandoverDetailsResponse getMine(long handoverId, long claimantId) {
        HandoverRepository.HandoverState state = handovers.findHandover(handoverId).orElseThrow(this::notFound);
        if (state.claimantId() != claimantId) {
            throw notFound();
        }
        return details(handoverId);
    }

    @Transactional(readOnly = true)
    public ReportPage<AdminHandoverSummaryResponse> listForAdmin(String outcome, int page, int size) {
        validatePage(page, size);
        String status = normalizeOutcome(outcome);
        long total = handovers.countForAdmin(status);
        return page(
                handovers.listForAdmin(status, size, (long) page * size),
                page,
                size,
                total);
    }

    @Transactional(readOnly = true)
    public HandoverDetailsResponse getForAdmin(long handoverId) {
        if (handovers.findHandover(handoverId).isEmpty()) {
            throw notFound();
        }
        return details(handoverId);
    }

    private void ensureCollectable(HandoverRepository.ClaimForHandover claim) {
        if (!"PUBLISHED".equals(claim.publicationStatus())
                || !"RESERVED_FOR_COLLECTION".equals(claim.foundItemStatus())) {
            throw conflict(
                    "ITEM_NOT_RESERVED",
                    "The found item must be published and reserved for an approved claim.");
        }
        if (claim.claimantId() == claim.reportOwnerId()) {
            throw conflict("INVALID_CLAIMANT", "A report owner cannot collect their own found-item report.");
        }
    }

    private void ensureNotSelfInitiated(HandoverRepository.ClaimForHandover claim, long actorId) {
        if (claim.claimantId() == actorId || claim.reportOwnerId() == actorId) {
            throw new AuthApiException(
                    HttpStatus.FORBIDDEN,
                    "HANDOVER_CONFLICT_OF_INTEREST",
                    "The claimant or found-report owner cannot administer this handover.");
        }
    }

    private void ensureNotSelfInitiated(HandoverRepository.HandoverState state, long actorId) {
        if (state.claimantId() == actorId || state.reportOwnerId() == actorId) {
            throw new AuthApiException(
                    HttpStatus.FORBIDDEN,
                    "HANDOVER_CONFLICT_OF_INTEREST",
                    "The claimant or found-report owner cannot administer this handover.");
        }
    }

    private HandoverDetailsResponse details(long handoverId) {
        HandoverRepository.HandoverDetailsRow row =
                handovers.findDetails(handoverId).orElseThrow(this::notFound);
        return new HandoverDetailsResponse(
                row.handoverId(),
                row.foundReportId(),
                row.reportTitle(),
                row.claimId(),
                row.claimantId(),
                row.claimantDisplayName(),
                row.outcome(),
                row.scheduledAt(),
                row.completedAt(),
                row.collectionInstructions(),
                row.completionNotes(),
                row.recordedBy(),
                row.createdAt(),
                handovers.history(handoverId));
    }

    private String normalizeOutcome(String outcome) {
        if (outcome == null || outcome.isBlank()) {
            return null;
        }
        String normalized = outcome.trim().toUpperCase(Locale.ROOT);
        if (!OUTCOMES.contains(normalized)) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_HANDOVER_OUTCOME",
                    "Handover outcome is invalid.");
        }
        return normalized;
    }

    private String normalizeOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PAGE",
                    "Page must be zero or greater and page size must be between 1 and 50.");
        }
    }

    private <T> ReportPage<T> page(List<T> content, int page, int size, long total) {
        return new ReportPage<>(
                content,
                page,
                size,
                total,
                total == 0 ? 0 : (int) ((total + size - 1) / size));
    }

    private AuthApiException notFound() {
        return new AuthApiException(HttpStatus.NOT_FOUND, "HANDOVER_NOT_FOUND", "Handover was not found.");
    }

    private AuthApiException conflict(String code, String message) {
        return new AuthApiException(HttpStatus.CONFLICT, code, message);
    }
}
