package edu.university.lostfound.notifications;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;

import edu.university.lostfound.auth.AuthApiException;
import edu.university.lostfound.auth.UserRepository;
import edu.university.lostfound.reports.ReportPage;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

    private static final int MAX_BODY_LENGTH = 500;
    private static final DateTimeFormatter HANDOVER_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'");

    private final NotificationRepository notifications;
    private final NotificationPushService push;
    private final UserRepository users;

    public NotificationService(
            NotificationRepository notifications,
            NotificationPushService push,
            UserRepository users) {
        this.notifications = notifications;
        this.push = push;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public ReportPage<NotificationResponse> listMine(
            long recipientId,
            boolean unreadOnly,
            int page,
            int size) {
        validatePage(page, size);
        long total = notifications.countForUser(recipientId, unreadOnly);
        return new ReportPage<>(
                notifications.listForUser(recipientId, unreadOnly, size, (long) page * size),
                page,
                size,
                total,
                total == 0 ? 0 : (int) ((total + size - 1) / size));
    }

    @Transactional(readOnly = true)
    public NotificationResponse getMine(long notificationId, long recipientId) {
        return notifications.findForUser(notificationId, recipientId)
                .orElseThrow(this::notFound);
    }

    @Transactional(readOnly = true)
    public long unreadCount(long recipientId) {
        return notifications.unreadCount(recipientId);
    }

    @Transactional
    public NotificationResponse markRead(long notificationId, long recipientId) {
        if (!notifications.markRead(notificationId, recipientId)) {
            throw notFound();
        }
        return notifications.findForUser(notificationId, recipientId).orElseThrow(this::notFound);
    }

    @Transactional
    public int markAllRead(long recipientId) {
        return notifications.markAllRead(recipientId);
    }

    public void claimSubmitted(long claimantId, long claimId, String reportTitle) {
        create(
                claimantId,
                "CLAIM_SUBMITTED",
                "Claim submitted",
                "Your claim for \"" + reportTitle + "\" was submitted and is pending review.",
                null,
                claimId,
                null,
                "claim-submitted:" + claimId);
        claimSubmittedToReviewers(claimId, reportTitle);
    }

    public void claimSubmittedToReviewers(long claimId, String reportTitle) {
        for (Long reviewerId : users.findReviewerIds()) {
            create(
                    reviewerId,
                    "CLAIM_SUBMITTED_REVIEW",
                    "New claim needs review",
                    "Someone submitted a private claim for \"" + reportTitle + "\".",
                    null,
                    claimId,
                    null,
                    "claim-review:" + claimId);
        }
    }

    public void matchSuggested(long recipientId, long suggestionId, String reportTitle) {
        create(
                recipientId,
                "MATCH_SUGGESTED",
                "Possible match found",
                "Your report \"" + reportTitle + "\" has a possible match. "
                        + "Take a look and check whether it is yours. A match is only a suggestion, not proof of ownership.",
                null,
                null,
                suggestionId,
                "match-suggested:" + suggestionId);
    }

    public void claimStatusChanged(
            long claimantId,
            long claimId,
            String reportTitle,
            String status,
            String reason) {
        String detail = switch (status) {
            case "APPROVED" -> "was approved";
            case "REJECTED" -> "was rejected";
            case "ADDITIONAL_INFO_REQUESTED" -> "needs more information";
            case "UNDER_REVIEW" -> "is under review";
            case "CANCELLED" -> "was canceled";
            default -> "was updated to " + status;
        };
        String body = "Your claim for \"" + reportTitle + "\" " + detail + ".";
        if (reason != null && !reason.isBlank()) {
            body += " Reason: " + reason;
        }
        create(
                claimantId,
                "CLAIM_STATUS_CHANGED",
                claimTitle(status),
                body,
                null,
                claimId,
                null,
                "claim-status:" + claimId + ":" + status + ":" + shortHash(reason));
    }

    public void reportModerated(
            long reporterId,
            long reportId,
            String reportTitle,
            String status,
            String reason) {
        String detail = switch (status) {
            case "PUBLISHED" -> "is now published";
            case "REJECTED" -> "was rejected";
            case "IN_REVIEW" -> "is under review";
            case "EXPIRED" -> "has expired";
            case "ARCHIVED" -> "was archived";
            default -> "was updated to " + status;
        };
        String body = "Your report \"" + reportTitle + "\" " + detail + ".";
        if (reason != null && !reason.isBlank()) {
            body += " Reason: " + reason;
        }
        create(
                reporterId,
                "REPORT_MODERATED",
                reportTitle(status),
                body,
                reportId,
                null,
                null,
                "report-moderated:" + reportId + ":" + status + ":" + shortHash(reason));
    }

    public void reportExpiring(long reporterId, long reportId, String reportTitle, LocalDateTime expiresAt) {
        create(
                reporterId,
                "REPORT_EXPIRING",
                "Report expiring soon",
                "Your report \"" + reportTitle + "\" is due to expire on "
                        + HANDOVER_TIME.format(expiresAt)
                        + ". Contact staff if it still needs to be listed.",
                reportId,
                null,
                null,
                "report-expiring:" + reportId + ":" + expiresAt.toLocalDate());
    }

    public void reportArchivedAfterExpiry(long reporterId, long reportId, String reportTitle) {
        create(
                reporterId,
                "REPORT_ARCHIVED",
                "Report archived after expiry",
                "Your report \"" + reportTitle
                        + "\" passed its expiry date and was archived. Its history is preserved.",
                reportId,
                null,
                null,
                "report-archived:" + reportId);
    }

    public void handoverScheduled(
            long claimantId,
            long handoverId,
            long reportId,
            String reportTitle,
            LocalDateTime scheduledAt) {
        create(
                claimantId,
                "HANDOVER_SCHEDULED",
                "Handover scheduled",
                "Your handover appointment for \"" + reportTitle + "\" is scheduled for "
                        + HANDOVER_TIME.format(scheduledAt) + ".",
                reportId,
                null,
                null,
                "handover-scheduled:" + handoverId);
    }

    public void handoverCancelled(
            long claimantId,
            long handoverId,
            long reportId,
            String reportTitle,
            String reason) {
        String body = "Your handover appointment for \"" + reportTitle
                + "\" was canceled. Your claim is still approved. Contact staff to book a new time.";
        if (reason != null && !reason.isBlank()) {
            body += " Reason: " + reason;
        }
        create(
                claimantId,
                "HANDOVER_CANCELLED",
                "Handover canceled",
                body,
                reportId,
                null,
                null,
                "handover-cancelled:" + handoverId);
    }

    public void handoverCompleted(
            long claimantId,
            long handoverId,
            long reportId,
            String reportTitle) {
        create(
                claimantId,
                "HANDOVER_COMPLETED",
                "Item handed over",
                "Your handover for \"" + reportTitle
                        + "\" is complete. The item is now marked as returned.",
                reportId,
                null,
                null,
                "handover-completed:" + handoverId);
    }

    public void matchConfirmed(long recipientId, long suggestionId, String reportTitle) {
        create(
                recipientId,
                "MATCH_CONFIRMED",
                "Possible match confirmed",
                "An admin confirmed a possible match for your report \""
                        + reportTitle + "\". Open the possible match to see the details.",
                null,
                null,
                suggestionId,
                "match-confirmed:" + suggestionId);
    }

    private void create(
            long recipientId,
            String eventType,
            String title,
            String body,
            Long reportId,
            Long claimId,
            Long suggestionId,
            String dedupeKey) {
        NotificationRepository.CreatedNotification created = notifications.createOnce(
                recipientId,
                eventType,
                truncate(title, 160),
                truncate(body, MAX_BODY_LENGTH),
                reportId,
                claimId,
                suggestionId,
                dedupeKey);
        if (created.created()) {
            notifications.findForUser(created.notificationId(), recipientId)
                    .ifPresent(row -> push.publishAfterCommit(recipientId, row));
        }
    }

    private String shortHash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest((value == null ? "" : value.strip()).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes).substring(0, 12);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime.", exception);
        }
    }

    private String claimTitle(String status) {
        return switch (status) {
            case "APPROVED" -> "Claim approved";
            case "REJECTED" -> "Claim rejected";
            case "ADDITIONAL_INFO_REQUESTED" -> "More information needed";
            case "UNDER_REVIEW" -> "Claim under review";
            case "CANCELLED" -> "Claim canceled";
            default -> "Claim updated";
        };
    }

    private String reportTitle(String status) {
        return switch (status) {
            case "PUBLISHED" -> "Report published";
            case "REJECTED" -> "Report rejected";
            case "IN_REVIEW" -> "Report under review";
            case "EXPIRED" -> "Report expired";
            case "ARCHIVED" -> "Report archived";
            default -> "Report status updated";
        };
    }

    private String truncate(String value, int maximumLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        if (trimmed.length() <= maximumLength) {
            return trimmed;
        }
        return trimmed.substring(0, maximumLength - 3) + "...";
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PAGE",
                    "Page must be zero or greater and page size must be between 1 and 50.");
        }
    }

    private AuthApiException notFound() {
        return new AuthApiException(
                HttpStatus.NOT_FOUND,
                "NOTIFICATION_NOT_FOUND",
                "Notification was not found.");
    }
}
