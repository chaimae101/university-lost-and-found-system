package edu.university.lostfound.reports;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import edu.university.lostfound.safekeeping.CustodyEventResponse;
import edu.university.lostfound.safekeeping.SafekeepingRepository;
import org.springframework.stereotype.Component;

/**
 * Evaluates whether a report has the information required to be published.
 * The same checks are returned to the moderation screen and enforced by the
 * moderation endpoint when an administrator chooses PUBLISHED.
 */
@Component
public class ReportPublishValidator {

    private final ReportRepository reports;
    private final SafekeepingRepository safekeeping;

    public ReportPublishValidator(ReportRepository reports, SafekeepingRepository safekeeping) {
        this.reports = reports;
        this.safekeeping = safekeeping;
    }

    public ReportPublishEvaluation evaluate(long reportId) {
        OwnedReportResponse report = reports.findReportForModerator(reportId)
                .orElseThrow(() -> new IllegalStateException("Report was not found while checking publish readiness."));
        List<ReportPublishCheck> checks = new ArrayList<>();

        boolean titlePresent = report.title() != null && !report.title().isBlank();
        checks.add(new ReportPublishCheck(
                "TITLE",
                "Item name",
                ReportPublishCheck.BLOCKER,
                titlePresent,
                titlePresent
                        ? "Item name is provided."
                        : "Add an item name before publishing."));

        boolean descriptionPresent = report.publicDescription() != null
                && !report.publicDescription().isBlank();
        checks.add(new ReportPublishCheck(
                "DESCRIPTION",
                "Public description",
                ReportPublishCheck.BLOCKER,
                descriptionPresent,
                descriptionPresent
                        ? "Public description is provided."
                        : "Add a public description before publishing."));

        boolean categoryActive = reports.categoryExists(report.categoryId());
        checks.add(new ReportPublishCheck(
                "CATEGORY",
                "Category",
                ReportPublishCheck.BLOCKER,
                categoryActive,
                categoryActive
                        ? "The selected category is active."
                        : "The selected category is inactive or missing."));

        boolean datePresent = report.occurredAt() != null;
        checks.add(new ReportPublishCheck(
                "DATE",
                "Date and time",
                ReportPublishCheck.BLOCKER,
                datePresent,
                datePresent
                        ? "The date and time are recorded."
                        : "Add the date and time the item was lost or found."));

        boolean locationPresent = report.eventLocationUnknown()
                || (report.eventLocationDescription() != null
                        && !report.eventLocationDescription().isBlank());
        String locationMessage;
        if (!locationPresent) {
            locationMessage = "Add a location description or mark the location as unknown.";
        } else if (report.eventLocationUnknown()) {
            locationMessage = "The location is marked as unknown. Location will not add to match scores.";
        } else {
            locationMessage = "Location: " + report.eventLocationDescription();
        }
        checks.add(new ReportPublishCheck(
                "LOCATION",
                "Location",
                ReportPublishCheck.BLOCKER,
                locationPresent,
                locationMessage));

        boolean hasPhoto = report.images() != null && !report.images().isEmpty();
        checks.add(new ReportPublishCheck(
                "PHOTO",
                "Uploaded photo",
                ReportPublishCheck.WARNING,
                hasPhoto,
                hasPhoto
                        ? report.images().size() + (report.images().size() == 1
                                ? " uploaded photo is available to review."
                                : " uploaded photos are available to review.")
                        : "No photo was uploaded. The public page will show a default illustration instead of an item photo."));

        if ("FOUND".equals(report.reportKind())) {
            addFoundReportChecks(reportId, checks);
        }

        List<String> blockers = checks.stream()
                .filter(check -> !check.passed() && ReportPublishCheck.BLOCKER.equals(check.severity()))
                .map(ReportPublishCheck::message)
                .toList();
        List<String> warnings = checks.stream()
                .filter(check -> !check.passed() && ReportPublishCheck.WARNING.equals(check.severity()))
                .map(ReportPublishCheck::message)
                .toList();
        return new ReportPublishEvaluation(List.copyOf(checks), blockers, warnings);
    }

    private void addFoundReportChecks(long reportId, List<ReportPublishCheck> checks) {
        Optional<SafekeepingRepository.FoundItemState> foundState = safekeeping.findFoundItem(reportId);
        Optional<CustodyEventResponse> currentCustody = safekeeping.currentCustody(reportId);

        if (currentCustody.isEmpty()) {
            checks.add(new ReportPublishCheck(
                    "FOUND_CUSTODY",
                    "Safekeeping record",
                    ReportPublishCheck.BLOCKER,
                    false,
                    "Record the item's safekeeping arrangement before publishing."));
        } else {
            CustodyEventResponse custody = currentCustody.get();
            checks.add(new ReportPublishCheck(
                    "FOUND_CUSTODY",
                    "Safekeeping record",
                    ReportPublishCheck.BLOCKER,
                    true,
                    "Safekeeping history is recorded."));

            SafekeepingRepository.ArrangementPolicy arrangement =
                    safekeeping.findArrangement(custody.arrangementCode()).orElse(null);
            boolean arrangementActive = arrangement != null;
            checks.add(new ReportPublishCheck(
                    "FOUND_ARRANGEMENT",
                    "Safekeeping arrangement",
                    ReportPublishCheck.BLOCKER,
                    arrangementActive,
                    arrangementActive
                            ? "Safekeeping arrangement: " + custody.arrangementName() + "."
                            : "The current safekeeping arrangement is inactive or missing."));
            if (arrangementActive) {
                boolean storageOk = !arrangement.requiresStorageLocation()
                        || custody.storageLocationId() != null;
                boolean custodianOk = !arrangement.requiresCustodian()
                        || custody.custodianUserId() != null;
                boolean detailsOk = storageOk && custodianOk;
                checks.add(new ReportPublishCheck(
                        "FOUND_STORAGE_DETAILS",
                        "Storage location and custodian",
                        ReportPublishCheck.BLOCKER,
                        detailsOk,
                        detailsOk
                                ? "Required storage location and custodian details are recorded."
                                : "Complete the required storage location or custodian for the current safekeeping arrangement."));
            }
        }

        if (foundState.isPresent()) {
            String status = foundState.get().foundItemStatus();
            if ("AVAILABLE".equals(status)) {
                checks.add(new ReportPublishCheck(
                        "FOUND_AVAILABILITY",
                        "Item availability",
                        ReportPublishCheck.INFO,
                        true,
                        "The item is available for claims once published."));
            } else if ("AWAITING_STORAGE".equals(status)) {
                checks.add(new ReportPublishCheck(
                        "FOUND_AVAILABILITY",
                        "Item availability",
                        ReportPublishCheck.WARNING,
                        false,
                        "The item is still awaiting storage. It can be published, but it cannot be claimed until its safekeeping is recorded and it becomes available."));
            } else {
                checks.add(new ReportPublishCheck(
                        "FOUND_AVAILABILITY",
                        "Item availability",
                        ReportPublishCheck.BLOCKER,
                        false,
                        "The item is already reserved or returned and cannot be published in its current state."));
            }
        }
    }
}
