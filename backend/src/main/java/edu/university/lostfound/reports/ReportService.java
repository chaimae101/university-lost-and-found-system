package edu.university.lostfound.reports;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Set;

import edu.university.lostfound.auth.AuthApiException;
import edu.university.lostfound.matches.MatchingRecomputeScheduler;
import edu.university.lostfound.notifications.NotificationService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    private static final Set<String> EDITABLE_PUBLICATION_STATES =
            Set.of("SUBMITTED", "IN_REVIEW", "PUBLISHED");
    private static final Set<String> WITHDRAWABLE_PUBLICATION_STATES =
            Set.of("SUBMITTED", "IN_REVIEW", "PUBLISHED");

    private final ReportRepository reports;
    private final MatchingRecomputeScheduler matchingRecompute;
    private final NotificationService notifications;
    private final ReportPublishValidator publishValidator;

    public ReportService(
            ReportRepository reports,
            MatchingRecomputeScheduler matchingRecompute,
            NotificationService notifications,
            ReportPublishValidator publishValidator) {
        this.reports = reports;
        this.matchingRecompute = matchingRecompute;
        this.notifications = notifications;
        this.publishValidator = publishValidator;
    }

    @Transactional
    public OwnedReportResponse createLost(long reporterId, LostReportRequest request) {
        LocationInput location = normalizeEventLocation(
                request.eventLocationId(),
                request.eventLocationDescription(),
                request.eventLocationUnknown());
        validateReferenceData(request.categoryId(), location.eventLocationId());
        long reportId = reports.createReport(
                "LOST",
                reporterId,
                request.title().trim(),
                request.publicDescription().trim(),
                request.categoryId(),
                location.eventLocationId(),
                location.unknown(),
                location.description(),
                request.occurredAt());
        reports.createLostDetails(reportId, normalizePrivateDetails(request.privateIdentifiers()));
        reports.createReportStatusHistory(reportId, null, "SUBMITTED", reporterId, "Report submitted");
        reports.audit(reporterId, "REPORT_CREATED", reportId, "Lost-item report submitted");
        return reports.findOwnedReport(reportId, reporterId).orElseThrow();
    }

    @Transactional
    public OwnedReportResponse createFound(long reporterId, FoundReportRequest request) {
        LocationInput location = normalizeEventLocation(
                request.eventLocationId(),
                request.eventLocationDescription(),
                request.eventLocationUnknown());
        validateReferenceData(request.categoryId(), location.eventLocationId());
        ReportRepository.StorageArrangementPolicy arrangement = reports
                .findStorageArrangement(normalizeArrangementCode(request.storageArrangementCode()))
                .orElseThrow(() -> new AuthApiException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_STORAGE_ARRANGEMENT",
                        "Select a configured safekeeping arrangement."));

        validateStorageLocation(request.storageLocationId());
        boolean locationConfirmed = !arrangement.requiresStorageLocation()
                || request.storageLocationId() != null;
        Long custodianId = arrangement.requiresCustodian() && arrangement.reporterMayBeCustodian()
                ? reporterId
                : null;
        boolean custodianConfirmed = !arrangement.requiresCustodian() || custodianId != null;
        String initialItemStatus = locationConfirmed && custodianConfirmed
                ? "AVAILABLE"
                : "AWAITING_STORAGE";

        long reportId = reports.createReport(
                "FOUND",
                reporterId,
                request.title().trim(),
                request.publicDescription().trim(),
                request.categoryId(),
                location.eventLocationId(),
                location.unknown(),
                location.description(),
                request.occurredAt());
        reports.createFoundDetails(
                reportId,
                initialItemStatus,
                normalizePrivateDetails(request.privateIdentifiers()),
                Boolean.TRUE.equals(request.valuable()));
        reports.createReportStatusHistory(reportId, null, "SUBMITTED", reporterId, "Report submitted");
        reports.createItemStateHistory(reportId, null, initialItemStatus, reporterId, "Found report submitted");

        String custodyEvent = locationConfirmed && request.storageLocationId() != null
                ? "DEPOSITED"
                : "REPORTED";
        reports.createCustodyEvent(
                reportId,
                arrangement.arrangementId(),
                request.storageLocationId(),
                custodianId,
                reporterId,
                custodyEvent,
                "Initial safekeeping arrangement reported",
                LocalDateTime.now(ZoneOffset.UTC));
        reports.audit(reporterId, "REPORT_CREATED", reportId, "Found-item report submitted");
        return reports.findOwnedReport(reportId, reporterId).orElseThrow();
    }

    @Transactional(readOnly = true)
    public ReportPage<PublicItemResponse> search(
            String kind,
            String keyword,
            Long categoryId,
            Long locationId,
            String locationKeyword,
            LocalDateTime from,
            LocalDateTime to,
            int page,
            int size,
            String sort,
            String direction) {
        String normalizedKind = normalizeKind(kind);
        if (from != null && to != null && from.isAfter(to)) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_DATE_RANGE",
                    "The start date must not be after the end date.");
        }
        if (page < 0 || size < 1 || size > 50) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PAGE",
                    "Page must be zero or greater and page size must be between 1 and 50.");
        }
        String safeSort = Set.of("createdAt", "occurredAt", "title").contains(sort)
                ? sort
                : "createdAt";
        String safeDirection = "ASC".equalsIgnoreCase(direction) ? "ASC" : "DESC";

        return reports.searchPublic(new ReportRepository.PublicSearchFilter(
                normalizedKind,
                normalizeSearchText(keyword),
                categoryId,
                locationId,
                normalizeSearchText(locationKeyword),
                from,
                to,
                page,
                size,
                safeSort,
                safeDirection));
    }

    @Transactional(readOnly = true)
    public PublicItemResponse getPublic(long reportId) {
        return reports.findPublicReport(reportId)
                .orElseThrow(() -> notFound());
    }

    @Transactional(readOnly = true)
    public OwnedReportResponse getOwned(long reportId, long userId) {
        return reports.findOwnedReport(reportId, userId)
                .orElseThrow(() -> notFound());
    }

    @Transactional(readOnly = true)
    public ReportPage<OwnedReportResponse> listOwned(
            long userId,
            String kind,
            String status,
            int page,
            int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PAGE",
                    "Page must be zero or greater and page size must be between 1 and 50.");
        }
        String normalizedKind = normalizeKind(kind);
        String normalizedStatus = normalizeReportStatus(status);
        long total = reports.countOwnedReports(userId, normalizedKind, normalizedStatus);
        long offset = (long) page * size;
        return new ReportPage<>(
                reports.listOwnedReports(userId, normalizedKind, normalizedStatus, size, offset),
                page,
                size,
                total,
                total == 0 ? 0 : (int) ((total + size - 1) / size));
    }

    @Transactional(readOnly = true)
    public ReportPage<PublicItemResponse> listForModeration(
            String kind,
            String status,
            int page,
            int size) {
        validatePage(page, size);
        return reports.listForModeration(
                normalizeKind(kind),
                normalizeReportStatus(status),
                page,
                size);
    }

    @Transactional(readOnly = true)
    public OwnedReportResponse getForModeration(long reportId) {
        return reports.findReportForModerator(reportId)
                .orElseThrow(() -> notFound());
    }

    @Transactional
    public OwnedReportResponse updateOwned(long reportId, long userId, UpdateReportRequest request) {
        ReportRepository.ReportState state = requireOwnedState(reportId, userId);
        if (!EDITABLE_PUBLICATION_STATES.contains(state.publicationStatus())) {
            throw new AuthApiException(
                    HttpStatus.CONFLICT,
                    "REPORT_NOT_EDITABLE",
                    "This report can no longer be edited.");
        }
        if ("LOST".equals(state.kind()) && "RECOVERED".equals(state.recoveryStatus())) {
            throw new AuthApiException(
                    HttpStatus.CONFLICT,
                    "REPORT_RECOVERED_LOCKED",
                    "A recovered lost-item report can no longer be edited.");
        }
        OwnedReportResponse before = reports.findOwnedReport(reportId, userId).orElseThrow(() -> notFound());
        LocationInput location = normalizeEventLocation(
                request.eventLocationId(),
                request.eventLocationDescription(),
                request.eventLocationUnknown());
        validateReferenceData(request.categoryId(), location.eventLocationId());
        boolean nextValuable = "LOST".equals(state.kind())
                ? false
                : request.valuable() == null ? before.valuable() : request.valuable();
        boolean publicContentChanged = publicContentChanged(before, request, location, nextValuable);

        reports.updateCommonReport(
                reportId,
                request.title().trim(),
                request.publicDescription().trim(),
                request.categoryId(),
                location.eventLocationId(),
                location.unknown(),
                location.description(),
                request.occurredAt());

        if ("LOST".equals(state.kind())) {
            reports.updateLostPrivateDetails(reportId, normalizePrivateDetails(request.privateIdentifiers()));
        } else {
            updateFoundDetails(reportId, userId, state, request);
        }
        reports.audit(userId, "REPORT_UPDATED", reportId, "Report details updated");
        // Only public-facing changes on an approved report require a fresh moderation
        // decision. Private identifiers and safekeeping-only edits stay published.
        if (publicContentChanged
                && "PUBLISHED".equals(state.publicationStatus())
                && reports.returnPublishedReportToReview(
                        reportId,
                        userId,
                        "Public report details edited by the owner; re-review required")) {
            reports.audit(
                    userId,
                    "REPORT_RESUBMITTED_FOR_REVIEW",
                    reportId,
                    "Public report details changed; report returned to moderation");
        }
        matchingRecompute.recomputeAfterCommit(reportId);
        return reports.findOwnedReport(reportId, userId).orElseThrow();
    }

    @Transactional
    public void withdrawOwned(long reportId, long userId) {
        ReportRepository.ReportState state = requireOwnedState(reportId, userId);
        if (!WITHDRAWABLE_PUBLICATION_STATES.contains(state.publicationStatus())) {
            throw new AuthApiException(
                    HttpStatus.CONFLICT,
                    "REPORT_NOT_WITHDRAWABLE",
                    "This report can no longer be withdrawn.");
        }
        if ("LOST".equals(state.kind()) && "RECOVERED".equals(state.recoveryStatus())) {
            throw new AuthApiException(
                    HttpStatus.CONFLICT,
                    "REPORT_RECOVERED_LOCKED",
                    "A recovered lost-item report can no longer be withdrawn.");
        }
        if ("FOUND".equals(state.kind())) {
            if ("RESERVED_FOR_COLLECTION".equals(state.foundItemStatus())
                    || "RETURNED".equals(state.foundItemStatus())
                    || reports.hasActiveClaim(reportId)) {
                throw new AuthApiException(
                        HttpStatus.CONFLICT,
                        "REPORT_HAS_ACTIVE_CLAIM",
                        "A found report with an active claim or handover cannot be withdrawn.");
            }
        }
        reports.changePublicationStatus(reportId, state.publicationStatus(), "WITHDRAWN");
        reports.createReportStatusHistory(
                reportId,
                state.publicationStatus(),
                "WITHDRAWN",
                userId,
                "Withdrawn by report owner");
        reports.audit(userId, "REPORT_WITHDRAWN", reportId, "Report withdrawn by its owner");
        matchingRecompute.recomputeAfterCommit(reportId);
    }

    @Transactional
    public OwnedReportResponse markLostItemRecovered(long reportId, long userId, RecoveryRequest request) {
        ReportRepository.ReportState state = requireOwnedState(reportId, userId);
        if (!"LOST".equals(state.kind())) {
            throw new AuthApiException(
                    HttpStatus.CONFLICT,
                    "NOT_A_LOST_REPORT",
                    "Only a lost-item report can be marked recovered.");
        }
        if (!"OPEN".equals(state.recoveryStatus())) {
            throw new AuthApiException(
                    HttpStatus.CONFLICT,
                    "ITEM_ALREADY_RECOVERED",
                    "This lost-item report is already marked recovered.");
        }

        String reason = normalizePrivateDetails(request.reason());
        reports.changeLostRecoveryStatus(reportId, "OPEN", "RECOVERED");
        reports.createLostRecoveryHistory(reportId, "OPEN", "RECOVERED", userId, reason);
        reports.audit(userId, "LOST_ITEM_RECOVERED", reportId, "Lost item marked recovered");
        matchingRecompute.recomputeAfterCommit(reportId);
        return reports.findOwnedReport(reportId, userId).orElseThrow();
    }

    @Transactional
    public void moderate(long reportId, long moderatorId, ModerationRequest request) {
        ReportRepository.ReportState state =
                reports.findStateForUpdate(reportId).orElseThrow(() -> notFound());
        String target = normalizeReportStatus(request.status());
        boolean allowed = switch (state.publicationStatus()) {
            case "SUBMITTED" -> Set.of("IN_REVIEW", "PUBLISHED", "REJECTED").contains(target);
            case "IN_REVIEW" -> Set.of("SUBMITTED", "PUBLISHED", "REJECTED").contains(target);
            case "PUBLISHED" -> Set.of("EXPIRED", "ARCHIVED").contains(target);
            default -> false;
        };
        if (!allowed) {
            throw new AuthApiException(
                    HttpStatus.CONFLICT,
                    "INVALID_REPORT_TRANSITION",
                    "That moderation status transition is not allowed.");
        }
        String reason = normalizePrivateDetails(request.reason());
        if ("REJECTED".equals(target) && reason == null) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "MODERATION_REASON_REQUIRED",
                    "Add a reason for rejecting the report.");
        }
        if ("PUBLISHED".equals(target)) {
            ReportPublishEvaluation evaluation = publishValidator.evaluate(reportId);
            if (!evaluation.publishAllowed()) {
                throw new AuthApiException(
                        HttpStatus.CONFLICT,
                        "REPORT_INCOMPLETE",
                        "This report cannot be published yet: "
                                + String.join(" ", evaluation.blockers()));
            }
        }
        if ("FOUND".equals(state.kind()) && Set.of("EXPIRED", "ARCHIVED").contains(target)) {
            if ("RESERVED_FOR_COLLECTION".equals(state.foundItemStatus())
                    || "RETURNED".equals(state.foundItemStatus())) {
                throw new AuthApiException(
                        HttpStatus.CONFLICT,
                        "ITEM_STATE_LOCKED",
                        "A found item that is reserved or returned through a claim or handover cannot be archived or expired.");
            }
            if (reports.hasActiveClaim(reportId)) {
                throw new AuthApiException(
                        HttpStatus.CONFLICT,
                        "REPORT_HAS_ACTIVE_CLAIM",
                        "A found report with an active claim cannot be archived or expired.");
            }
        }
        reports.changePublicationStatus(reportId, state.publicationStatus(), target);
        reports.createReportStatusHistory(
                reportId,
                state.publicationStatus(),
                target,
                moderatorId,
                reason);
        reports.audit(
                moderatorId,
                "REPORT_MODERATED",
                reportId,
                "Report moderation status changed from "
                        + state.publicationStatus() + " to " + target);
        if ("PUBLISHED".equals(target)) {
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            int expiryDays = settingInt("reports.default_expiry_days", 90);
            reports.applyExpiryOnPublish(reportId, now, now.plusDays(expiryDays));
        }
        if (state.reporterId() != moderatorId) {
            String reportTitle = reports.findReportForModerator(reportId)
                    .map(OwnedReportResponse::title)
                    .orElse("your report");
            notifications.reportModerated(
                    state.reporterId(),
                    reportId,
                    reportTitle,
                    target,
                    reason);
        }
        matchingRecompute.recomputeAfterCommit(reportId);
    }

    private void updateFoundDetails(
            long reportId,
            long reporterId,
            ReportRepository.ReportState state,
            UpdateReportRequest request) {
        if ("RESERVED_FOR_COLLECTION".equals(state.foundItemStatus())
                || "RETURNED".equals(state.foundItemStatus())
                || reports.hasActiveClaim(reportId)) {
            throw new AuthApiException(
                    HttpStatus.CONFLICT,
                    "REPORT_HAS_ACTIVE_CLAIM",
                    "A found report with an active claim or handover cannot be edited.");
        }
        if (request.storageArrangementCode() == null || request.storageArrangementCode().isBlank()) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "STORAGE_ARRANGEMENT_REQUIRED",
                    "A found report must specify a safekeeping arrangement.");
        }
        ReportRepository.StorageArrangementPolicy arrangement = reports
                .findStorageArrangement(normalizeArrangementCode(request.storageArrangementCode()))
                .orElseThrow(() -> new AuthApiException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_STORAGE_ARRANGEMENT",
                        "Select a configured safekeeping arrangement."));
        validateStorageLocation(request.storageLocationId());
        boolean locationConfirmed = !arrangement.requiresStorageLocation()
                || request.storageLocationId() != null;
        Long custodianId = arrangement.requiresCustodian() && arrangement.reporterMayBeCustodian()
                ? reporterId
                : null;
        boolean custodianConfirmed = !arrangement.requiresCustodian() || custodianId != null;
        String nextItemStatus = locationConfirmed && custodianConfirmed
                ? "AVAILABLE"
                : "AWAITING_STORAGE";
        if (!nextItemStatus.equals(state.foundItemStatus())) {
            reports.createItemStateHistory(
                    reportId,
                    state.foundItemStatus(),
                    nextItemStatus,
                    reporterId,
                    "Safekeeping arrangement updated");
        }
        reports.updateFoundDetails(
                reportId,
                normalizePrivateDetails(request.privateIdentifiers()),
                nextItemStatus,
                request.valuable() == null ? state.valuable() : request.valuable());
        reports.createCustodyEvent(
                reportId,
                arrangement.arrangementId(),
                request.storageLocationId(),
                custodianId,
                reporterId,
                locationConfirmed && request.storageLocationId() != null ? "DEPOSITED" : "REPORTED",
                "Safekeeping arrangement updated by report owner",
                LocalDateTime.now(ZoneOffset.UTC));
    }

    private boolean publicContentChanged(
            OwnedReportResponse before,
            UpdateReportRequest request,
            LocationInput location,
            boolean nextValuable) {
        return !sameText(before.title(), request.title().trim())
                || !sameText(before.publicDescription(), request.publicDescription().trim())
                || before.categoryId() != request.categoryId()
                || !java.util.Objects.equals(before.occurredAt(), request.occurredAt())
                || before.eventLocationUnknown() != location.unknown()
                || !java.util.Objects.equals(before.eventLocationId(), location.eventLocationId())
                || !sameText(before.eventLocationDescription(), location.description())
                || before.valuable() != nextValuable;
    }

    private static boolean sameText(String left, String right) {
        return java.util.Objects.equals(
                left == null ? "" : left.trim(),
                right == null ? "" : right.trim());
    }

    private int settingInt(String key, int fallback) {
        return reports.findSetting(key)
                .map(String::trim)
                .map(value -> {
                    try {
                        int parsed = Integer.parseInt(value);
                        return parsed > 0 ? parsed : fallback;
                    } catch (NumberFormatException exception) {
                        return fallback;
                    }
                })
                .orElse(fallback);
    }

    private LocationInput normalizeEventLocation(
            Long eventLocationId,
            String eventLocationDescription,
            Boolean eventLocationUnknown) {
        if (Boolean.TRUE.equals(eventLocationUnknown)) {
            if (eventLocationId != null
                    || (eventLocationDescription != null && !eventLocationDescription.isBlank())) {
                throw new AuthApiException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_LOCATION_CHOICE",
                        "Choose either an unknown location or a location description, not both.");
            }
            return new LocationInput(true, null, null);
        }
        String description = eventLocationDescription == null
                ? ""
                : eventLocationDescription.trim();
        if (description.isEmpty()) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "LOCATION_DESCRIPTION_REQUIRED",
                    "Add a location description or mark the location as unknown.");
        }
        return new LocationInput(false, eventLocationId, description);
    }

    private record LocationInput(boolean unknown, Long eventLocationId, String description) {
    }

    private void validateReferenceData(long categoryId, Long eventLocationId) {
        if (!reports.categoryExists(categoryId)) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_CATEGORY",
                    "Select an active item category.");
        }
        if (eventLocationId != null && !reports.campusLocationExists(eventLocationId)) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_EVENT_LOCATION",
                    "Select an active campus location.");
        }
    }

    private void validateStorageLocation(Long storageLocationId) {
        if (storageLocationId != null && !reports.isActiveStorageLocation(storageLocationId)) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_STORAGE_LOCATION",
                    "Select an active configured storage location.");
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PAGE",
                    "Page must be zero or greater and page size must be between 1 and 50.");
        }
    }

    private ReportRepository.ReportState requireOwnedState(long reportId, long userId) {
        ReportRepository.ReportState state = reports.findState(reportId).orElseThrow(() -> notFound());
        if (state.reporterId() != userId) {
            throw notFound();
        }
        return state;
    }

    private String normalizeKind(String kind) {
        if (kind == null || kind.isBlank()) {
            return null;
        }
        String normalized = kind.trim().toUpperCase();
        if (!"LOST".equals(normalized) && !"FOUND".equals(normalized)) {
            throw new AuthApiException(HttpStatus.BAD_REQUEST, "INVALID_REPORT_KIND", "Report type is invalid.");
        }
        return normalized;
    }

    private String normalizeReportStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String normalized = status.trim().toUpperCase();
        if (!Set.of("SUBMITTED", "IN_REVIEW", "PUBLISHED", "REJECTED", "WITHDRAWN", "EXPIRED", "ARCHIVED")
                .contains(normalized)) {
            throw new AuthApiException(HttpStatus.BAD_REQUEST, "INVALID_REPORT_STATUS", "Report status is invalid.");
        }
        return normalized;
    }

    private String normalizeSearchText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim();
        if (normalized.length() > 200) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "SEARCH_TERM_TOO_LONG",
                    "Search terms must not exceed 200 characters.");
        }
        return normalized;
    }

    private String normalizeArrangementCode(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizePrivateDetails(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private AuthApiException notFound() {
        return new AuthApiException(HttpStatus.NOT_FOUND, "REPORT_NOT_FOUND", "Report was not found.");
    }
}
