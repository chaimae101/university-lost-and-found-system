package edu.university.lostfound.reports;

import java.nio.file.Path;
import java.util.List;

import edu.university.lostfound.auth.AuthApiException;
import edu.university.lostfound.matches.MatchingRecomputeScheduler;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ReportImageService {

    private static final int MAX_IMAGES_PER_REPORT = 5;
    private final ReportRepository reports;
    private final ReportImageStorage storage;
    private final MatchingRecomputeScheduler matchingRecompute;

    public ReportImageService(
            ReportRepository reports,
            ReportImageStorage storage,
            MatchingRecomputeScheduler matchingRecompute) {
        this.reports = reports;
        this.storage = storage;
        this.matchingRecompute = matchingRecompute;
    }

    @Transactional
    public ReportImageResponse upload(
            long reportId,
            long userId,
            MultipartFile upload,
            String altText) {
        // Lock the report row so concurrent uploads for the same report are
        // serialized and cannot both pass the five-photo limit check.
        ReportRepository.ReportState state = requireEditableOwner(reportId, userId, true);
        if (reports.imageCount(reportId) >= MAX_IMAGES_PER_REPORT) {
            throw new AuthApiException(HttpStatus.CONFLICT, "IMAGE_LIMIT_REACHED",
                    "A report can have up to 5 photos.");
        }
        ReportImageStorage.StoredFile file = storage.store(upload);
        try {
            long imageId = reports.createImage(
                    reportId,
                    userId,
                    file.objectKey(),
                    file.mediaType(),
                    file.sizeBytes(),
                    file.sha256Hex(),
                    normalizeAltText(altText));
            registerRollbackCleanup(file.objectKey());
            reports.audit(userId, "REPORT_IMAGE_ADDED", reportId, "Report image added");
            returnPublishedReportToReview(reportId, userId, state);
            matchingRecompute.recomputeAfterCommit(reportId);
            return reports.imagesForReport(reportId).stream()
                    .filter(image -> image.imageId() == imageId)
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("Saved image metadata could not be reloaded."));
        } catch (RuntimeException exception) {
            storage.delete(file.objectKey());
            throw exception;
        }
    }

    @Transactional
    public ReportImageResponse replace(
            long reportId,
            long imageId,
            long userId,
            MultipartFile upload,
            String altText) {
        ReportRepository.ReportState state = requireEditableOwner(reportId, userId);
        ReportRepository.ImageRow existing = reports.findImage(reportId, imageId)
                .orElseThrow(this::notFound);
        ReportImageStorage.StoredFile file = storage.store(upload);
        try {
            if (!reports.replaceImage(
                    reportId,
                    imageId,
                    file.objectKey(),
                    file.mediaType(),
                    file.sizeBytes(),
                    file.sha256Hex(),
                    normalizeAltText(altText))) {
                throw notFound();
            }
            registerRollbackCleanup(file.objectKey());
            registerCommitCleanup(existing.objectKey());
            reports.audit(userId, "REPORT_IMAGE_REPLACED", reportId, "Report image replaced");
            returnPublishedReportToReview(reportId, userId, state);
            matchingRecompute.recomputeAfterCommit(reportId);
            return reports.imagesForReport(reportId).stream()
                    .filter(image -> image.imageId() == imageId)
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("Replaced image metadata could not be reloaded."));
        } catch (RuntimeException exception) {
            storage.delete(file.objectKey());
            throw exception;
        }
    }

    @Transactional
    public void delete(long reportId, long imageId, long userId) {
        ReportRepository.ReportState state = requireEditableOwner(reportId, userId);
        ReportRepository.ImageRow image = reports.findImage(reportId, imageId)
                .orElseThrow(this::notFound);
        if (!reports.deleteImage(reportId, imageId)) {
            throw notFound();
        }
        registerCommitCleanup(image.objectKey());
        reports.audit(userId, "REPORT_IMAGE_REMOVED", reportId, "Report image removed");
        returnPublishedReportToReview(reportId, userId, state);
        matchingRecompute.recomputeAfterCommit(reportId);
    }

    private void returnPublishedReportToReview(
            long reportId,
            long userId,
            ReportRepository.ReportState stateBeforeChange) {
        if ("PUBLISHED".equals(stateBeforeChange.publicationStatus())
                && reports.returnPublishedReportToReview(
                        reportId,
                        userId,
                        "Report photo changed by the owner; re-review required")) {
            reports.audit(
                    userId,
                    "REPORT_RESUBMITTED_FOR_REVIEW",
                    reportId,
                    "Report photo changed; report returned to moderation");
        }
    }

    @Transactional(readOnly = true)
    public ImageDownload download(
            long reportId,
            long imageId,
            Long userId,
            boolean staffOrAdmin) {
        ReportRepository.ImageRow image = reports.findImage(reportId, imageId)
                .orElseThrow(this::notFound);
        ReportRepository.ReportState state = reports.findState(reportId)
                .orElseThrow(this::notFound);
        boolean published = "PUBLISHED".equals(state.publicationStatus());
        boolean owner = userId != null && state.reporterId() == userId;
        if (!published && !owner && !staffOrAdmin) {
            throw notFound();
        }
        // Returned found-item photos are no longer exposed on public routes; owners and
        // staff retain access for audit and handover records.
        if (!owner && !staffOrAdmin
                && "FOUND".equals(state.kind())
                && "RETURNED".equals(state.foundItemStatus())) {
            throw notFound();
        }
        return new ImageDownload(
                new FileSystemResource(storage.existingFile(image.objectKey())),
                image.mediaType(),
                published);
    }

    private ReportRepository.ReportState requireEditableOwner(long reportId, long userId) {
        return requireEditableOwner(reportId, userId, false);
    }

    private ReportRepository.ReportState requireEditableOwner(long reportId, long userId, boolean lockForUpdate) {
        ReportRepository.ReportState state = (lockForUpdate
                        ? reports.findStateForUpdate(reportId)
                        : reports.findState(reportId))
                .orElseThrow(this::notFound);
        if (state.reporterId() != userId) {
            throw notFound();
        }
        boolean editablePublication = List.of("SUBMITTED", "IN_REVIEW", "PUBLISHED")
                .contains(state.publicationStatus());
        boolean foundBlocked = "FOUND".equals(state.kind())
                && (List.of("RESERVED_FOR_COLLECTION", "RETURNED").contains(state.foundItemStatus())
                    || reports.hasActiveClaim(reportId));
        boolean lostRecovered = "LOST".equals(state.kind()) && "RECOVERED".equals(state.recoveryStatus());
        if (!editablePublication || foundBlocked || lostRecovered) {
            throw new AuthApiException(HttpStatus.CONFLICT, "REPORT_IMAGES_LOCKED",
                    "Photos can no longer be changed for this report.");
        }
        return state;
    }

    private void registerRollbackCleanup(String objectKey) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    storage.delete(objectKey);
                }
            }
        });
    }

    private void registerCommitCleanup(String objectKey) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            storage.delete(objectKey);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                storage.delete(objectKey);
            }
        });
    }

    private String normalizeAltText(String altText) {
        return altText == null || altText.isBlank() ? null : altText.trim();
    }

    private AuthApiException notFound() {
        return new AuthApiException(HttpStatus.NOT_FOUND, "REPORT_IMAGE_NOT_FOUND",
                "Report image was not found.");
    }

    public record ImageDownload(Resource resource, String mediaType, boolean publicCacheable) {
    }
}
