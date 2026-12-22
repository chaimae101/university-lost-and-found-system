package edu.university.lostfound.safekeeping;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Locale;

import edu.university.lostfound.auth.AuthApiException;
import edu.university.lostfound.matches.MatchingRecomputeScheduler;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SafekeepingService {

    private final SafekeepingRepository safekeeping;
    private final MatchingRecomputeScheduler matchingRecompute;

    public SafekeepingService(
            SafekeepingRepository safekeeping,
            MatchingRecomputeScheduler matchingRecompute) {
        this.safekeeping = safekeeping;
        this.matchingRecompute = matchingRecompute;
    }

    @Transactional(readOnly = true)
    public SafekeepingDetailsResponse get(long reportId) {
        SafekeepingRepository.FoundItemState state =
                safekeeping.findFoundItem(reportId).orElseThrow(this::notFound);
        return details(state);
    }

    @Transactional
    public SafekeepingDetailsResponse recordCustodyEvent(
            long reportId,
            long actorId,
            CustodyEventRequest request) {
        if (request.eventType() != CustodyEventType.DEPOSITED
                && request.eventType() != CustodyEventType.TRANSFERRED) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_CUSTODY_EVENT_TYPE",
                    "Custody events can only be recorded as DEPOSITED or TRANSFERRED.");
        }
        SafekeepingRepository.FoundItemState state =
                safekeeping.lockFoundItem(reportId).orElseThrow(this::notFound);
        if ("RETURNED".equals(state.foundItemStatus())) {
            throw conflict("ITEM_ALREADY_RETURNED", "Safekeeping cannot be changed after an item is returned.");
        }
        if ("AWAITING_STORAGE".equals(state.foundItemStatus())
                && request.eventType() != CustodyEventType.DEPOSITED) {
            throw conflict(
                    "DEPOSIT_REQUIRED",
                    "An item awaiting storage must first be recorded as deposited.");
        }
        if ("RESERVED_FOR_COLLECTION".equals(state.foundItemStatus())
                && request.eventType() != CustodyEventType.TRANSFERRED) {
            throw conflict(
                    "RESERVED_ITEM_TRANSFER_ONLY",
                    "A reserved item can only be transferred before handover.");
        }
        validateOccurredAt(request.occurredAt());

        CustodyEventResponse previous = safekeeping.currentCustody(reportId)
                .orElseThrow(() -> conflict("CUSTODY_HISTORY_MISSING", "The found item has no custody history."));
        if (request.occurredAt().isBefore(previous.occurredAt())) {
            throw conflict(
                    "CUSTODY_EVENT_OUT_OF_ORDER",
                    "Safekeeping events must not predate the latest recorded custody event.");
        }

        SafekeepingRepository.ArrangementPolicy arrangement = safekeeping
                .findArrangement(request.arrangementCode().trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new AuthApiException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_STORAGE_ARRANGEMENT",
                        "Select an active configured safekeeping arrangement."));
        validateStorageDetails(state, arrangement, request.storageLocationId(), request.custodianUserId());

        safekeeping.addCustodyEvent(
                reportId,
                arrangement,
                previous.arrangementId(),
                previous.storageLocationId(),
                previous.custodianUserId(),
                request.storageLocationId(),
                request.custodianUserId(),
                actorId,
                request.eventType().name(),
                normalizeOptional(request.notes()),
                request.occurredAt());

        if ("AWAITING_STORAGE".equals(state.foundItemStatus())) {
            changeAvailability(
                    state,
                    "AVAILABLE",
                    actorId,
                    "Custody details recorded and verified by an administrator");
            matchingRecompute.recomputeAfterCommit(reportId);
        }
        safekeeping.audit(
                actorId,
                "CUSTODY_EVENT_RECORDED",
                reportId,
                "Custody event recorded: " + request.eventType().name()
                        + " (" + previous.arrangementName() + " -> " + arrangement.displayName() + ")");
        return details(safekeeping.lockFoundItem(reportId).orElseThrow(this::notFound));
    }

    @Transactional
    public SafekeepingDetailsResponse updateAvailability(
            long reportId,
            long actorId,
            FoundAvailabilityRequest request) {
        SafekeepingRepository.FoundItemState state =
                safekeeping.lockFoundItem(reportId).orElseThrow(this::notFound);
        if (request.status() == null) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "FOUND_STATUS_REQUIRED",
                    "Select an availability status.");
        }
        String target = request.status().name();
        if (!"AWAITING_STORAGE".equals(target) && !"AVAILABLE".equals(target)) {
            throw conflict(
                    "INVALID_SAFEKEEPING_TRANSITION",
                    "Claim approval and physical handover control reserved and returned states.");
        }
        String current = state.foundItemStatus();
        if (!"AWAITING_STORAGE".equals(current) && !"AVAILABLE".equals(current)) {
            throw conflict(
                    "ITEM_STATE_CONTROLLED_BY_CLAIMS_OR_HANDOVER",
                    "A reserved or returned item's availability is controlled by the claim/handover workflow.");
        }
        if (current.equals(target)) {
            return details(state);
        }
        String reason = request.reason() == null ? null : request.reason().trim();
        if (reason == null || reason.isBlank()) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "AVAILABILITY_REASON_REQUIRED",
                    "A reason is required for an availability change.");
        }

        if ("AVAILABLE".equals(target)) {
            CustodyEventResponse custody = safekeeping.currentCustody(reportId)
                    .orElseThrow(() -> conflict(
                            "CUSTODY_DETAILS_REQUIRED",
                            "Record safekeeping details before making this item available."));
            SafekeepingRepository.ArrangementPolicy arrangement = safekeeping
                    .findArrangement(custody.arrangementCode())
                    .orElseThrow(() -> conflict(
                            "CUSTODY_ARRANGEMENT_INACTIVE",
                            "The current safekeeping arrangement is no longer active."));
            validateStorageDetails(
                    state,
                    arrangement,
                    custody.storageLocationId(),
                    custody.custodianUserId());
        } else if (safekeeping.hasActiveClaim(reportId)) {
            throw conflict(
                    "ITEM_HAS_ACTIVE_CLAIMS",
                    "Availability cannot be suspended while claims are pending or approved.");
        }

        changeAvailability(state, target, actorId, reason);
        matchingRecompute.recomputeAfterCommit(reportId);
        safekeeping.audit(
                actorId,
                "ITEM_AVAILABILITY_CHANGED",
                reportId,
                "Found-item availability changed to " + target);
        return details(safekeeping.lockFoundItem(reportId).orElseThrow(this::notFound));
    }

    private void validateStorageDetails(
            SafekeepingRepository.FoundItemState report,
            SafekeepingRepository.ArrangementPolicy arrangement,
            Long storageLocationId,
            Long custodianUserId) {
        if (arrangement.requiresStorageLocation() && storageLocationId == null) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "STORAGE_LOCATION_REQUIRED",
                    "This safekeeping arrangement requires a configured storage location.");
        }
        if (storageLocationId != null && !safekeeping.isActiveStorageLocation(storageLocationId)) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_STORAGE_LOCATION",
                    "Select an active configured storage location.");
        }
        if (arrangement.requiresCustodian() && custodianUserId == null) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "CUSTODIAN_REQUIRED",
                    "This safekeeping arrangement requires a custodian.");
        }
        if (custodianUserId == null) {
            return;
        }
        boolean isReporterCustodian = custodianUserId == report.reporterId();
        if (isReporterCustodian && arrangement.reporterMayBeCustodian()) {
            return;
        }
        if (!safekeeping.isActiveUser(custodianUserId)
                || !safekeeping.hasStaffOrAdminRole(custodianUserId)) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_CUSTODIAN",
                    "The custodian must be an active designated staff member or administrator.");
        }
    }

    private void changeAvailability(
            SafekeepingRepository.FoundItemState state,
            String next,
            long actorId,
            String reason) {
        if (!safekeeping.changeAvailability(state.reportId(), state.foundItemStatus(), next)) {
            throw conflict("ITEM_STATUS_CHANGED", "The found-item status changed; refresh and try again.");
        }
        safekeeping.recordAvailabilityChange(
                state.reportId(),
                state.foundItemStatus(),
                next,
                actorId,
                reason);
    }

    private SafekeepingDetailsResponse details(SafekeepingRepository.FoundItemState state) {
        return new SafekeepingDetailsResponse(
                state.reportId(),
                state.title(),
                state.publicationStatus(),
                state.foundItemStatus(),
                safekeeping.currentCustody(state.reportId()).orElse(null),
                safekeeping.custodyHistory(state.reportId()),
                safekeeping.availabilityHistory(state.reportId()),
                safekeeping.hasActiveClaim(state.reportId()));
    }

    private void validateOccurredAt(LocalDateTime occurredAt) {
        if (occurredAt.isAfter(LocalDateTime.now(ZoneOffset.UTC))) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "CUSTODY_EVENT_IN_FUTURE",
                    "A custody event cannot be recorded in the future.");
        }
    }

    private String normalizeOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private AuthApiException notFound() {
        return new AuthApiException(
                HttpStatus.NOT_FOUND,
                "FOUND_REPORT_NOT_FOUND",
                "Found report was not found.");
    }

    private AuthApiException conflict(String code, String message) {
        return new AuthApiException(HttpStatus.CONFLICT, code, message);
    }
}
