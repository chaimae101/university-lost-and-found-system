package edu.university.lostfound.notifications;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import edu.university.lostfound.auth.AuthUser;
import edu.university.lostfound.auth.LoginRequest;
import edu.university.lostfound.auth.RegisterRequest;
import edu.university.lostfound.auth.UserRepository;
import edu.university.lostfound.claims.ClaimDecisionRequest;
import edu.university.lostfound.claims.ClaimStatus;
import edu.university.lostfound.claims.ClaimSubmissionRequest;
import edu.university.lostfound.handovers.CancelHandoverRequest;
import edu.university.lostfound.handovers.CompleteHandoverRequest;
import edu.university.lostfound.handovers.CreateHandoverRequest;
import edu.university.lostfound.matches.MatchReviewRequest;
import edu.university.lostfound.matches.MatchReviewStatus;
import edu.university.lostfound.matches.MatchingRecomputeScheduler;
import edu.university.lostfound.reports.FoundReportRequest;
import edu.university.lostfound.reports.LostReportRequest;
import edu.university.lostfound.reports.ModerationRequest;
import edu.university.lostfound.security.JwtTokenService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class NotificationIntegrationTest {

    private static final String PASSWORD = "Notification Integration Password 63!";

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenService jwtTokens;

    @Autowired
    private NotificationService notifications;

    @Autowired
    private MatchingRecomputeScheduler matchingRecompute;

    private String emailPrefix;
    private final List<String> testEmails = new ArrayList<>();
    private final List<Long> reportIds = new ArrayList<>();
    private BrowserSession reporter;
    private BrowserSession claimant;
    private BrowserSession otherUser;
    private BrowserSession lostOwner;
    private BrowserSession administrator;
    private long reporterId;
    private long claimantId;
    private long lostOwnerId;
    private long bagsCategoryId;
    private long otherCategoryId;
    private String adminBearer;

    @BeforeEach
    void createNotificationActors() throws Exception {
        emailPrefix = "notification-it-" + UUID.randomUUID();
        testEmails.clear();
        reportIds.clear();

        reporter = registerAndLogin("reporter");
        claimant = registerAndLogin("claimant");
        otherUser = registerAndLogin("other");
        lostOwner = registerAndLogin("lost-owner");
        reporterId = userId("reporter");
        claimantId = userId("claimant");
        lostOwnerId = userId("lost-owner");

        administrator = createAdministrator();
        bagsCategoryId = categoryId("BAGS");
        otherCategoryId = categoryId("OTHER");
    }

    @AfterEach
    void cleanNotificationFixtures() {
        matchingRecompute.awaitIdle(10_000);
        for (Long reportId : reportIds) {
            List<Long> handoverIds = jdbc.queryForList(
                    "SELECT handover_id FROM handover_records WHERE found_report_id = ?",
                    Long.class,
                    reportId);
            for (Long handoverId : handoverIds) {
                jdbc.update("DELETE FROM handover_status_history WHERE handover_id = ?", handoverId);
                jdbc.update("DELETE FROM handover_records WHERE handover_id = ?", handoverId);
            }

            List<Long> claimIds = jdbc.queryForList(
                    "SELECT claim_id FROM claims WHERE found_report_id = ?",
                    Long.class,
                    reportId);
            for (Long claimId : claimIds) {
                jdbc.update("DELETE FROM notifications WHERE claim_id = ?", claimId);
                jdbc.update(
                        "DELETE FROM audit_logs WHERE resource_type = 'CLAIM' AND resource_id = ?",
                        claimId);
                jdbc.update("DELETE FROM claimant_responses WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM claim_evidence WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM claim_status_history WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM claim_declarations WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM claims WHERE claim_id = ?", claimId);
            }

            List<Long> suggestionIds = jdbc.queryForList(
                    """
                    SELECT suggestion_id FROM match_suggestions
                    WHERE lost_report_id = ? OR found_report_id = ?
                    """,
                    Long.class,
                    reportId,
                    reportId);
            for (Long suggestionId : suggestionIds) {
                jdbc.update("DELETE FROM notifications WHERE suggestion_id = ?", suggestionId);
                jdbc.update("DELETE FROM match_review_history WHERE suggestion_id = ?", suggestionId);
                jdbc.update("DELETE FROM match_factors WHERE suggestion_id = ?", suggestionId);
                jdbc.update("DELETE FROM match_dismissals WHERE suggestion_id = ?", suggestionId);
                jdbc.update("DELETE FROM match_suggestions WHERE suggestion_id = ?", suggestionId);
            }

            jdbc.update("DELETE FROM notifications WHERE report_id = ?", reportId);
            jdbc.update(
                    "DELETE FROM audit_logs WHERE resource_type IN ('REPORT', 'SAFEKEEPING') AND resource_id = ?",
                    reportId);
            jdbc.update("DELETE FROM custody_events WHERE found_report_id = ?", reportId);
            jdbc.update("DELETE FROM item_state_history WHERE found_report_id = ?", reportId);
            jdbc.update("DELETE FROM report_status_history WHERE report_id = ?", reportId);
            jdbc.update("DELETE FROM found_report_details WHERE report_id = ?", reportId);
            jdbc.update("DELETE FROM lost_report_details WHERE report_id = ?", reportId);
            jdbc.update("DELETE FROM item_reports WHERE report_id = ?", reportId);
        }
        jdbc.update(
                "DELETE FROM audit_logs WHERE resource_type = 'MATCH_SETTINGS' AND actor_id IN (SELECT user_id FROM users WHERE email LIKE ?)",
                emailPrefix + "-%");
        for (String email : testEmails) {
            List<Long> ids = jdbc.queryForList("SELECT user_id FROM users WHERE email = ?", Long.class, email);
            for (Long id : ids) {
                jdbc.update("DELETE FROM notifications WHERE recipient_id = ?", id);
                jdbc.update("DELETE FROM audit_logs WHERE actor_id = ?", id);
                jdbc.update("DELETE FROM revoked_tokens WHERE user_id = ?", id);
                jdbc.update("DELETE FROM user_roles WHERE user_id = ? OR assigned_by = ?", id, id);
                jdbc.update("DELETE FROM users WHERE user_id = ?", id);
            }
        }
    }

    @Test
    void claimNotificationsArePrivateReadableAndCounted() throws Exception {
        long reportId = createPublishedFoundReport(
                reporter,
                otherCategoryId,
                "Notification test found item",
                "Synthetic report for notification workflow tests.",
                "PRIVATE_FOUND_NOTIFICATION_IDENTIFIER");
        String privateSubmission = "PRIVATE_CLAIM_NOTIFICATION_SUBMISSION";
        long claimId = submitClaim(claimant, reportId, privateSubmission);

        HttpResponse<String> initialInbox = get(claimant, "/api/v1/notifications");
        assertEquals(200, initialInbox.statusCode(), initialInbox.body());
        JsonNode initialPage = objectMapper.readTree(initialInbox.body());
        assertEquals(1, initialPage.path("totalItems").asInt());
        JsonNode submitted = initialPage.path("content").get(0);
        assertEquals("CLAIM_SUBMITTED", submitted.path("eventType").asText());
        assertEquals(claimId, submitted.path("claimId").asLong());
        assertTrue(submitted.path("readAt").isNull() || submitted.path("readAt").isMissingNode());
        assertTrue(submitted.path("body").asText().contains("pending review"));
        assertFalse(submitted.path("body").asText().contains(privateSubmission));

        assertEquals(1, objectMapper.readTree(
                get(claimant, "/api/v1/notifications/unread-count").body())
                .path("unreadCount").asInt());
        assertEquals(0, objectMapper.readTree(get(otherUser, "/api/v1/notifications").body())
                .path("totalItems").asInt());
        assertEquals(401, get(anonymous(), "/api/v1/notifications").statusCode());
        assertEquals(400, get(claimant, "/api/v1/notifications?size=51").statusCode());

        long notificationId = submitted.path("notificationId").asLong();
        assertEquals(404, get(otherUser, "/api/v1/notifications/" + notificationId).statusCode());
        assertEquals(404, patchJson(
                otherUser,
                "/api/v1/notifications/" + notificationId + "/read",
                fetchCsrf(otherUser),
                null).statusCode());

        HttpResponse<String> approved = patchJson(
                administrator,
                "/api/v1/admin/claims/" + claimId + "/status",
                fetchCsrf(administrator),
                new ClaimDecisionRequest(ClaimStatus.APPROVED, "Ownership verified at the property desk."),
                adminBearer);
        assertEquals(200, approved.statusCode(), approved.body());

        JsonNode updatedPage = objectMapper.readTree(get(claimant, "/api/v1/notifications").body());
        assertEquals(2, updatedPage.path("totalItems").asInt());
        JsonNode approvedNotification = updatedPage.path("content").get(0);
        assertEquals("CLAIM_STATUS_CHANGED", approvedNotification.path("eventType").asText());
        assertEquals(claimId, approvedNotification.path("claimId").asLong());
        assertTrue(approvedNotification.path("body").asText().contains("approved"));
        assertTrue(approvedNotification.path("body").asText().contains("Ownership verified"));
        assertFalse(approvedNotification.path("body").asText().contains(privateSubmission));

        assertEquals(2, objectMapper.readTree(
                get(claimant, "/api/v1/notifications/unread-count").body())
                .path("unreadCount").asInt());

        HttpResponse<String> marked = patchJson(
                claimant,
                "/api/v1/notifications/" + notificationId + "/read",
                fetchCsrf(claimant),
                null);
        assertEquals(200, marked.statusCode(), marked.body());
        JsonNode markedJson = objectMapper.readTree(marked.body());
        assertFalse(markedJson.path("readAt").isNull());
        assertEquals(1, objectMapper.readTree(
                get(claimant, "/api/v1/notifications/unread-count").body())
                .path("unreadCount").asInt());
        assertEquals(200, patchJson(
                claimant,
                "/api/v1/notifications/" + notificationId + "/read",
                fetchCsrf(claimant),
                null).statusCode());

        JsonNode unreadOnlyPage = objectMapper.readTree(
                get(claimant, "/api/v1/notifications?unreadOnly=true").body());
        assertEquals(1, unreadOnlyPage.path("totalItems").asInt());
        assertEquals("CLAIM_STATUS_CHANGED", unreadOnlyPage.path("content").get(0).path("eventType").asText());

        HttpResponse<String> readAll = postJson(
                claimant,
                "/api/v1/notifications/read-all",
                fetchCsrf(claimant),
                null,
                null);
        assertEquals(200, readAll.statusCode(), readAll.body());
        assertEquals(1, objectMapper.readTree(readAll.body()).path("updated").asInt());
        assertEquals(0, objectMapper.readTree(
                get(claimant, "/api/v1/notifications/unread-count").body())
                .path("unreadCount").asInt());
        assertEquals(0, objectMapper.readTree(
                get(claimant, "/api/v1/notifications?unreadOnly=true").body())
                .path("totalItems").asInt());
    }

    @Test
    void handoverLifecycleNotifiesClaimantForEachAppointmentOutcome() throws Exception {
        long reportId = createPublishedFoundReport(
                reporter,
                otherCategoryId,
                "Notification handover item",
                "Synthetic report for handover notification tests.",
                "PRIVATE_HANDOVER_IDENTIFIER");
        long claimId = submitClaim(claimant, reportId, "Claimant knows the synthetic handover mark.");
        approveClaim(claimId);

        long handoverId = scheduleHandover(claimId);
        cancelHandover(handoverId);
        long rescheduledHandoverId = scheduleHandover(claimId);
        completeHandover(rescheduledHandoverId);

        List<String> handoverEvents = jdbc.queryForList(
                """
                SELECT event_type FROM notifications
                WHERE recipient_id = ? AND event_type LIKE 'HANDOVER_%'
                ORDER BY notification_id DESC
                """,
                String.class,
                claimantId);
        assertEquals(
                List.of(
                        "HANDOVER_COMPLETED",
                        "HANDOVER_SCHEDULED",
                        "HANDOVER_CANCELLED",
                        "HANDOVER_SCHEDULED"),
                handoverEvents);
        assertEquals(4, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND event_type LIKE 'HANDOVER_%'
                  AND report_id = ?
                """,
                Integer.class,
                claimantId,
                reportId));
        assertEquals(0, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND event_type LIKE 'HANDOVER_%'
                  AND claim_id IS NOT NULL
                """,
                Integer.class,
                claimantId));

        JsonNode handoverPage = objectMapper.readTree(get(claimant, "/api/v1/notifications").body());
        assertTrue(handoverPage.path("totalItems").asInt() >= 6);
        assertFalse(handoverPage.toString().contains("PRIVATE_HANDOVER_IDENTIFIER"));
    }

    @Test
    void duplicateNotificationEventsAreSuppressedAtTheDatabaseRoot() throws Exception {
        String title = "Duplicate-guard notification item";
        long reportId = createPublishedFoundReport(
                reporter,
                otherCategoryId,
                title,
                "Synthetic report for notification deduplication tests.",
                "PRIVATE_DUPLICATE_IDENTIFIER");
        long claimId = submitClaim(claimant, reportId, "Claimant evidence for deduplication test.");

        notifications.claimSubmitted(claimantId, claimId, title);
        notifications.claimStatusChanged(
                claimantId, claimId, title, "APPROVED", "Ownership verified at the desk.");
        notifications.claimStatusChanged(
                claimantId, claimId, title, "APPROVED", "Ownership verified at the desk.");

        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND claim_id = ? AND event_type = 'CLAIM_SUBMITTED'
                """,
                Integer.class,
                claimantId,
                claimId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND claim_id = ? AND event_type = 'CLAIM_STATUS_CHANGED'
                """,
                Integer.class,
                claimantId,
                claimId));
        String dedupeKey = jdbc.queryForObject(
                """
                SELECT dedupe_key FROM notifications
                WHERE recipient_id = ? AND claim_id = ? AND event_type = 'CLAIM_SUBMITTED'
                """,
                String.class,
                claimantId,
                claimId);
        assertNotNull(dedupeKey);

        assertThrows(DuplicateKeyException.class, () -> jdbc.update(
                """
                INSERT INTO notifications
                    (recipient_id, event_type, title, body, claim_id, dedupe_key)
                VALUES (?, 'CLAIM_SUBMITTED', 'Duplicate', 'Duplicate', ?, ?)
                """,
                claimantId,
                claimId,
                dedupeKey));
    }

    @Test
    void newClaimNotifiesActiveStaffAndAdministratorsOnceWithoutPrivateDetails() throws Exception {
        String staffEmail = newEmail("reviewer");
        long staffId = users.create(staffEmail, passwordEncoder.encode(PASSWORD), "Notification staff");
        users.assignRole(staffId, "USER", null);
        users.assignRole(staffId, "STAFF", null);
        BrowserSession staffBrowser = newBrowser();
        HttpResponse<String> staffLogin = postJson(
                staffBrowser,
                "/api/v1/auth/login",
                fetchCsrf(staffBrowser),
                new LoginRequest(staffEmail, PASSWORD),
                null);
        assertEquals(200, staffLogin.statusCode(), staffLogin.body());

        String suspendedStaffEmail = newEmail("suspended-staff");
        long suspendedStaffId = users.create(
                suspendedStaffEmail, passwordEncoder.encode(PASSWORD), "Suspended Notification staff");
        users.assignRole(suspendedStaffId, "USER", null);
        users.assignRole(suspendedStaffId, "STAFF", null);
        jdbc.update("UPDATE users SET account_status = 'SUSPENDED' WHERE user_id = ?", suspendedStaffId);

        long foundId = createPublishedFoundReport(
                reporter,
                bagsCategoryId,
                "Blue canvas pencil case",
                "Blue canvas pencil case with a white zip and a red eraser inside.",
                "PRIVATE_STAFF_NOTIFICATION_IDENTIFIER");
        String privateSubmission = "The inner pocket has a library stamp and a spare key.";
        long claimId = submitClaim(claimant, foundId, privateSubmission);

        long adminId = userId("admin");
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND claim_id = ? AND event_type = 'CLAIM_SUBMITTED_REVIEW'
                """,
                Integer.class,
                adminId,
                claimId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND claim_id = ? AND event_type = 'CLAIM_SUBMITTED_REVIEW'
                """,
                Integer.class,
                staffId,
                claimId));
        assertEquals(0, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND claim_id = ? AND event_type = 'CLAIM_SUBMITTED_REVIEW'
                """,
                Integer.class,
                suspendedStaffId,
                claimId));
        assertEquals(0, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE claim_id = ? AND (title LIKE '%library stamp%' OR body LIKE '%library stamp%')
                """,
                Integer.class,
                claimId));

        JsonNode staffInbox = objectMapper.readTree(get(staffBrowser, "/api/v1/notifications?size=50").body());
        boolean staffCanSeeReviewNotification = false;
        for (JsonNode item : staffInbox.path("content")) {
            if ("CLAIM_SUBMITTED_REVIEW".equals(item.path("eventType").asText())
                    && item.path("claimId").asLong() == claimId) {
                staffCanSeeReviewNotification = true;
            }
        }
        assertTrue(staffCanSeeReviewNotification, staffInbox.toString());

        // Re-emitting the same logical event does not create duplicate notifications for either recipient.
        notifications.claimSubmitted(claimantId, claimId, "Blue canvas pencil case");
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND claim_id = ? AND event_type = 'CLAIM_SUBMITTED_REVIEW'
                """,
                Integer.class,
                adminId,
                claimId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND claim_id = ? AND event_type = 'CLAIM_SUBMITTED_REVIEW'
                """,
                Integer.class,
                staffId,
                claimId));
    }

    @Test
    void moderationAndConfirmedMatchesNotifyOwnersWithoutPrivateFacts() throws Exception {
        String lostTitle = "Blue leather wallet with silver clasp";
        String foundTitle = "Blue leather wallet with silver clasp";
        String privateFoundIdentifier = "PRIVATE_FOUND_NOTIFICATION_MATCH";
        long lostId = createLostReport(
                lostOwner,
                bagsCategoryId,
                lostTitle,
                "Blue leather wallet with silver clasp and a small tear.");
        long foundId = createFoundReport(
                reporter,
                bagsCategoryId,
                foundTitle,
                "Blue leather wallet with silver clasp and a small tear.",
                privateFoundIdentifier);
        publish(lostId);
        publish(foundId);

        JsonNode lostOwnerInbox = objectMapper.readTree(get(lostOwner, "/api/v1/notifications").body());
        assertEquals(2, lostOwnerInbox.path("totalItems").asInt());
        List<String> lostOwnerEvents = new ArrayList<>();
        lostOwnerInbox.path("content").forEach(notification ->
                lostOwnerEvents.add(notification.path("eventType").asText()));
        assertTrue(lostOwnerEvents.contains("REPORT_MODERATED"), lostOwnerEvents.toString());
        assertTrue(lostOwnerEvents.contains("MATCH_SUGGESTED"), lostOwnerEvents.toString());
        assertFalse(lostOwnerInbox.toString().contains(privateFoundIdentifier));

        long suggestionId = jdbc.queryForObject(
                """
                SELECT suggestion_id FROM match_suggestions
                WHERE lost_report_id = ? AND found_report_id = ?
                """,
                Long.class,
                lostId,
                foundId);
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND suggestion_id = ? AND event_type = 'MATCH_SUGGESTED'
                """,
                Integer.class,
                lostOwnerId,
                suggestionId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND suggestion_id = ? AND event_type = 'MATCH_SUGGESTED'
                """,
                Integer.class,
                reporterId,
                suggestionId));
        String suggestedBody = jdbc.queryForObject(
                """
                SELECT body FROM notifications
                WHERE recipient_id = ? AND suggestion_id = ? AND event_type = 'MATCH_SUGGESTED'
                """,
                String.class,
                lostOwnerId,
                suggestionId);
        assertTrue(suggestedBody.contains(lostTitle));
        assertFalse(suggestedBody.contains(privateFoundIdentifier));
        assertTrue(suggestedBody.contains("not proof of ownership"));
        HttpResponse<String> confirmed = patchJson(
                administrator,
                "/api/v1/admin/matches/" + suggestionId + "/review",
                fetchCsrf(administrator),
                new MatchReviewRequest(
                        MatchReviewStatus.CONFIRMED,
                        "The public report facts are consistent."),
                adminBearer);
        assertEquals(200, confirmed.statusCode(), confirmed.body());

        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND suggestion_id = ? AND event_type = 'MATCH_CONFIRMED'
                """,
                Integer.class,
                lostOwnerId,
                suggestionId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND suggestion_id = ? AND event_type = 'MATCH_CONFIRMED'
                """,
                Integer.class,
                reporterId,
                suggestionId));
        notifications.matchConfirmed(lostOwnerId, suggestionId, lostTitle);
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND suggestion_id = ? AND event_type = 'MATCH_CONFIRMED'
                """,
                Integer.class,
                lostOwnerId,
                suggestionId));
        String lostOwnerBody = jdbc.queryForObject(
                """
                SELECT body FROM notifications
                WHERE recipient_id = ? AND suggestion_id = ? AND event_type = 'MATCH_CONFIRMED'
                """,
                String.class,
                lostOwnerId,
                suggestionId);
        assertTrue(lostOwnerBody.contains(lostTitle));
        assertFalse(lostOwnerBody.contains(privateFoundIdentifier));
        assertEquals(0, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND event_type = 'MATCH_CONFIRMED'
                """,
                Integer.class,
                userId("admin")));
    }

    private long createPublishedFoundReport(
            BrowserSession owner,
            long categoryId,
            String title,
            String description,
            String privateIdentifiers) throws Exception {
        long reportId = createFoundReport(owner, categoryId, title, description, privateIdentifiers);
        publish(reportId);
        return reportId;
    }

    private long createLostReport(
            BrowserSession owner,
            long categoryId,
            String title,
            String description) throws Exception {
        HttpResponse<String> response = postJson(
                owner,
                "/api/v1/reports/lost",
                fetchCsrf(owner),
                new LostReportRequest(
                        title,
                        description,
                        categoryId,
                        null,
                        "North Library second floor",
                        LocalDateTime.now(ZoneOffset.UTC).minusHours(3),
                        "PRIVATE_LOST_NOTIFICATION_IDENTIFIER"),
                null);
        assertEquals(201, response.statusCode(), response.body());
        long reportId = objectMapper.readTree(response.body()).path("reportId").asLong();
        reportIds.add(reportId);
        return reportId;
    }

    private long createFoundReport(
            BrowserSession owner,
            long categoryId,
            String title,
            String description,
            String privateIdentifiers) throws Exception {
        HttpResponse<String> response = postJson(
                owner,
                "/api/v1/reports/found",
                fetchCsrf(owner),
                new FoundReportRequest(
                        title,
                        description,
                        categoryId,
                        null,
                        "North Library second floor",
                        LocalDateTime.now(ZoneOffset.UTC).minusHours(2),
                        "FINDER_HELD",
                        null,
                        privateIdentifiers),
                null);
        assertEquals(201, response.statusCode(), response.body());
        long reportId = objectMapper.readTree(response.body()).path("reportId").asLong();
        reportIds.add(reportId);
        return reportId;
    }

    private void publish(long reportId) throws Exception {
        HttpResponse<String> response = patchJson(
                administrator,
                "/api/v1/admin/reports/" + reportId + "/moderation",
                fetchCsrf(administrator),
                new ModerationRequest("PUBLISHED", "Synthetic notification test report."),
                adminBearer);
        assertEquals(204, response.statusCode(), response.body());
        assertTrue(
                matchingRecompute.awaitIdle(15_000),
                "Matching recomputation did not finish in time.");
    }

    private long submitClaim(BrowserSession claimantBrowser, long reportId, String privateSubmission)
            throws Exception {
        String displayName = objectMapper.readTree(get(claimantBrowser, "/api/v1/users/me").body())
                .path("displayName").asText();
        HttpResponse<String> response = postJson(
                claimantBrowser,
                "/api/v1/claims",
                fetchCsrf(claimantBrowser),
                new ClaimSubmissionRequest(reportId, privateSubmission, true, displayName),
                null);
        assertEquals(201, response.statusCode(), response.body());
        return objectMapper.readTree(response.body()).path("claimId").asLong();
    }

    private void approveClaim(long claimId) throws Exception {
        HttpResponse<String> response = patchJson(
                administrator,
                "/api/v1/admin/claims/" + claimId + "/status",
                fetchCsrf(administrator),
                new ClaimDecisionRequest(ClaimStatus.APPROVED, "Synthetic ownership verified."),
                adminBearer);
        assertEquals(200, response.statusCode(), response.body());
    }

    private long scheduleHandover(long claimId) throws Exception {
        HttpResponse<String> response = postJson(
                administrator,
                "/api/v1/admin/handovers",
                fetchCsrf(administrator),
                new CreateHandoverRequest(
                        claimId,
                        LocalDateTime.now(ZoneOffset.UTC).plusHours(2),
                        "Collect at the campus property desk."),
                adminBearer);
        assertEquals(201, response.statusCode(), response.body());
        return objectMapper.readTree(response.body()).path("handoverId").asLong();
    }

    private void cancelHandover(long handoverId) throws Exception {
        HttpResponse<String> response = patchJson(
                administrator,
                "/api/v1/admin/handovers/" + handoverId + "/cancel",
                fetchCsrf(administrator),
                new CancelHandoverRequest("The claimant requested a different time."),
                adminBearer);
        assertEquals(200, response.statusCode(), response.body());
    }

    private void completeHandover(long handoverId) throws Exception {
        HttpResponse<String> response = patchJson(
                administrator,
                "/api/v1/admin/handovers/" + handoverId + "/complete",
                fetchCsrf(administrator),
                new CompleteHandoverRequest(
                        LocalDateTime.now(ZoneOffset.UTC),
                        "The claimant received and acknowledged the item."),
                adminBearer);
        assertEquals(200, response.statusCode(), response.body());
    }

    private BrowserSession createAdministrator() throws Exception {
        String email = newEmail("admin");
        long userId = users.create(email, passwordEncoder.encode(PASSWORD), "Notification admin");
        users.assignRole(userId, "USER", null);
        users.assignRole(userId, "ADMIN", userId);
        AuthUser user = users.findById(userId).orElseThrow();
        adminBearer = jwtTokens.issue(user).value();
        BrowserSession session = newBrowser();
        fetchCsrf(session);
        return session;
    }

    private BrowserSession registerAndLogin(String label) throws Exception {
        String email = newEmail(label);
        BrowserSession session = newBrowser();
        HttpResponse<String> registered = postJson(
                session,
                "/api/v1/auth/register",
                fetchCsrf(session),
                new RegisterRequest(email, "Notification " + label, PASSWORD),
                null);
        assertEquals(201, registered.statusCode(), registered.body());
        assertEquals(200, postJson(
                session,
                "/api/v1/auth/login",
                fetchCsrf(session),
                new LoginRequest(email, PASSWORD),
                null).statusCode());
        return session;
    }

    private long userId(String label) {
        return users.findByEmail(emailPrefix + "-" + label + "@example.test")
                .orElseThrow()
                .userId();
    }

    private long categoryId(String code) {
        return jdbc.queryForObject(
                "SELECT category_id FROM categories WHERE category_code = ?",
                Long.class,
                code);
    }

    private String newEmail(String label) {
        String email = emailPrefix + "-" + label + "@example.test";
        testEmails.add(email);
        return email;
    }

    private BrowserSession anonymous() {
        return newBrowser();
    }

    private BrowserSession newBrowser() {
        CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        HttpClient client = HttpClient.newBuilder()
                .cookieHandler(cookies)
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        return new BrowserSession(client, cookies);
    }

    private String fetchCsrf(BrowserSession browser) throws Exception {
        HttpResponse<String> response = send(browser, "GET", "/api/v1/auth/csrf", null, null, null);
        assertEquals(204, response.statusCode());
        return browser.cookies().getCookieStore().getCookies().stream()
                .filter(cookie -> "XSRF-TOKEN".equals(cookie.getName()))
                .map(HttpCookie::getValue)
                .findFirst()
                .orElseThrow(() -> new AssertionError("CSRF cookie was not set."));
    }

    private HttpResponse<String> get(BrowserSession browser, String path) throws Exception {
        return get(browser, path, null);
    }

    private HttpResponse<String> get(BrowserSession browser, String path, String bearer) throws Exception {
        return send(browser, "GET", path, null, null, bearer);
    }

    private HttpResponse<String> postJson(
            BrowserSession browser,
            String path,
            String csrf,
            Object body,
            String bearer) throws Exception {
        return send(
                browser,
                "POST",
                path,
                csrf,
                body == null ? null : objectMapper.writeValueAsString(body),
                bearer);
    }

    private HttpResponse<String> patchJson(
            BrowserSession browser,
            String path,
            String csrf,
            Object body) throws Exception {
        return patchJson(browser, path, csrf, body, null);
    }

    private HttpResponse<String> patchJson(
            BrowserSession browser,
            String path,
            String csrf,
            Object body,
            String bearer) throws Exception {
        return send(
                browser,
                "PATCH",
                path,
                csrf,
                body == null ? null : objectMapper.writeValueAsString(body),
                bearer);
    }

    private HttpResponse<String> send(
            BrowserSession browser,
            String method,
            String path,
            String csrf,
            String body,
            String bearer) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path))
                .header("Accept", "application/json");
        if (body != null) {
            request.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body));
        } else {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        }
        if (csrf != null) {
            request.header("X-XSRF-TOKEN", csrf);
        }
        if (bearer != null) {
            request.header("Authorization", "Bearer " + bearer);
        }
        return browser.client().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }

    private record BrowserSession(HttpClient client, CookieManager cookies) {
    }
}
