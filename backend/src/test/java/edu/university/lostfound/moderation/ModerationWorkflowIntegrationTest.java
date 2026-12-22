package edu.university.lostfound.moderation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
import edu.university.lostfound.reports.FoundReportRequest;
import edu.university.lostfound.reports.LostReportRequest;
import edu.university.lostfound.reports.ModerationRequest;
import edu.university.lostfound.reports.OwnedReportResponse;
import edu.university.lostfound.security.JwtTokenService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ModerationWorkflowIntegrationTest {

    private static final String PASSWORD = "Moderation Workflow Password 91!";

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

    private String emailPrefix;
    private final List<String> testEmails = new ArrayList<>();
    private final List<Long> reportIds = new ArrayList<>();
    private BrowserSession reporter;
    private BrowserSession claimant;
    private BrowserSession staff;
    private BrowserSession administrator;
    private long reporterId;
    private long claimantId;
    private long staffId;
    private long otherCategoryId;
    private long documentsCategoryId;
    private String staffBearer;
    private String adminBearer;

    @BeforeEach
    void createActors() throws Exception {
        emailPrefix = "moderation-it-" + UUID.randomUUID();
        testEmails.clear();
        reportIds.clear();

        reporter = registerAndLogin("reporter");
        claimant = registerAndLogin("claimant");
        reporterId = userId("reporter");
        claimantId = userId("claimant");

        staffId = createPrivilegedAccount("staff", "STAFF");
        staffBearer = jwtTokens.issue(users.findById(staffId).orElseThrow()).value();
        staff = newBrowser();
        fetchCsrf(staff);

        long adminId = createPrivilegedAccount("admin", "ADMIN");
        adminBearer = jwtTokens.issue(users.findById(adminId).orElseThrow()).value();
        administrator = newBrowser();
        fetchCsrf(administrator);

        otherCategoryId = categoryId("OTHER");
        documentsCategoryId = categoryId("DOCUMENTS");
    }

    @AfterEach
    void cleanFixtures() {
        for (Long reportId : reportIds) {
            List<Long> claimIds = jdbc.queryForList(
                    "SELECT claim_id FROM claims WHERE found_report_id = ?",
                    Long.class,
                    reportId);
            for (Long claimId : claimIds) {
                jdbc.update("DELETE FROM notifications WHERE claim_id = ?", claimId);
                jdbc.update(
                        "DELETE FROM audit_logs WHERE resource_type = 'CLAIM' AND resource_id = ?",
                        claimId);
                jdbc.update("DELETE FROM handover_status_history WHERE handover_id IN (SELECT handover_id FROM handover_records WHERE claim_id = ?)", claimId);
                jdbc.update("DELETE FROM handover_records WHERE claim_id = ?", claimId);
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
            jdbc.update("DELETE FROM lost_recovery_history WHERE lost_report_id = ?", reportId);
            jdbc.update("DELETE FROM report_status_history WHERE report_id = ?", reportId);
            jdbc.update("DELETE FROM found_report_details WHERE report_id = ?", reportId);
            jdbc.update("DELETE FROM lost_report_details WHERE report_id = ?", reportId);
            jdbc.update("DELETE FROM item_reports WHERE report_id = ?", reportId);
        }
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
    void staffModerationDecisionsArePersistedAuditedAndNotified() throws Exception {
        OwnedReportResponse rejectedReport = createLost(
                "Grey hoodie with a faculty logo",
                "Grey hoodie with a small faculty logo on the chest.",
                "Shirt logo stitched in red thread");
        OwnedReportResponse publishedReport = createLost(
                "Calculus textbook with handwritten notes",
                "Calculus textbook with a blue cover and handwritten notes in the margins.",
                "Name written inside the front cover");

        assertEquals(403, get(claimant, "/api/v1/admin/reports?status=SUBMITTED").statusCode());
        assertEquals(403, patchJson(
                claimant,
                "/api/v1/admin/reports/" + rejectedReport.reportId() + "/moderation",
                fetchCsrf(claimant),
                new ModerationRequest("REJECTED", "Students cannot moderate."),
                null).statusCode());
        assertEquals(403, get(staff, "/api/v1/admin/accounts", staffBearer).statusCode());
        assertEquals(403, get(staff, "/api/v1/admin/analytics/overview", staffBearer).statusCode());
        assertEquals(403, get(staff, "/api/v1/admin/audit-logs", staffBearer).statusCode());
        assertEquals(403, get(staff, "/api/v1/admin/matching/settings", staffBearer).statusCode());
        assertEquals(403, get(staff, "/api/v1/admin/safekeeping/settings", staffBearer).statusCode());

        HttpResponse<String> queue = get(staff, "/api/v1/admin/reports?status=SUBMITTED&kind=LOST", staffBearer);
        assertEquals(200, queue.statusCode(), queue.body());
        assertTrue(queue.body().contains(Long.toString(rejectedReport.reportId())));
        assertFalse(queue.body().contains("Shirt logo stitched in red thread"));
        HttpResponse<String> detail = get(
                staff,
                "/api/v1/admin/reports/" + rejectedReport.reportId(),
                staffBearer);
        assertEquals(200, detail.statusCode(), detail.body());
        assertTrue(detail.body().contains("Shirt logo stitched in red thread"));

        HttpResponse<String> missingReason = patchJson(
                staff,
                "/api/v1/admin/reports/" + rejectedReport.reportId() + "/moderation",
                fetchCsrf(staff),
                new ModerationRequest("REJECTED", "   "),
                staffBearer);
        assertEquals(400, missingReason.statusCode(), missingReason.body());
        assertTrue(missingReason.body().contains("MODERATION_REASON_REQUIRED"));
        assertEquals("SUBMITTED", publicationStatus(rejectedReport.reportId()));

        HttpResponse<String> rejected = patchJson(
                staff,
                "/api/v1/admin/reports/" + rejectedReport.reportId() + "/moderation",
                fetchCsrf(staff),
                new ModerationRequest("REJECTED", "Add a clearer public identifier."),
                staffBearer);
        assertEquals(204, rejected.statusCode(), rejected.body());
        assertEquals("REJECTED", publicationStatus(rejectedReport.reportId()));
        assertEquals(404, get(newBrowser(), "/api/v1/items/" + rejectedReport.reportId()).statusCode());
        assertEquals("Add a clearer public identifier.", jdbc.queryForObject(
                """
                SELECT reason FROM report_status_history
                WHERE report_id = ? AND from_status = 'SUBMITTED' AND to_status = 'REJECTED'
                ORDER BY history_id DESC LIMIT 1
                """,
                String.class,
                rejectedReport.reportId()));
        assertEquals(staffId, jdbc.queryForObject(
                """
                SELECT changed_by FROM report_status_history
                WHERE report_id = ? AND to_status = 'REJECTED'
                ORDER BY history_id DESC LIMIT 1
                """,
                Long.class,
                rejectedReport.reportId()));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE actor_id = ? AND action_code = 'REPORT_MODERATED'
                  AND resource_type = 'REPORT' AND resource_id = ?
                  AND event_summary LIKE '%SUBMITTED to REJECTED%'
                """,
                Integer.class,
                staffId,
                rejectedReport.reportId()));
        String rejectedNotification = jdbc.queryForObject(
                """
                SELECT body FROM notifications
                WHERE recipient_id = ? AND report_id = ? AND event_type = 'REPORT_MODERATED'
                """,
                String.class,
                reporterId,
                rejectedReport.reportId());
        assertTrue(rejectedNotification.contains("Add a clearer public identifier."));
        assertFalse(rejectedNotification.contains("Shirt logo stitched in red thread"));

        HttpResponse<String> published = patchJson(
                staff,
                "/api/v1/admin/reports/" + publishedReport.reportId() + "/moderation",
                fetchCsrf(staff),
                new ModerationRequest("PUBLISHED", "Public facts are clear."),
                staffBearer);
        assertEquals(204, published.statusCode(), published.body());
        assertEquals("PUBLISHED", publicationStatus(publishedReport.reportId()));

        HttpResponse<String> publicItem = get(newBrowser(), "/api/v1/items/" + publishedReport.reportId());
        assertEquals(200, publicItem.statusCode(), publicItem.body());
        assertFalse(publicItem.body().contains("Name written inside the front cover"));
        assertFalse(publicItem.body().contains("privateIdentifiers"));
        HttpResponse<String> publicSearch = get(
                newBrowser(),
                "/api/v1/items?keyword=" + urlEncode("calculus textbook with handwriting"));
        assertEquals(200, publicSearch.statusCode(), publicSearch.body());
        assertTrue(publicSearch.body().contains(Long.toString(publishedReport.reportId())));
        assertFalse(publicSearch.body().contains("Name written inside the front cover"));

        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND report_id = ? AND event_type = 'REPORT_MODERATED'
                """,
                Integer.class,
                reporterId,
                publishedReport.reportId()));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE actor_id = ? AND action_code = 'REPORT_MODERATED'
                  AND resource_type = 'REPORT' AND resource_id = ?
                  AND event_summary LIKE '%SUBMITTED to PUBLISHED%'
                """,
                Integer.class,
                staffId,
                publishedReport.reportId()));

        HttpResponse<String> audit = get(
                administrator,
                "/api/v1/admin/audit-logs?actionCode=REPORT_MODERATED&resourceType=REPORT&resourceId="
                        + rejectedReport.reportId(),
                adminBearer);
        assertEquals(200, audit.statusCode(), audit.body());
        JsonNode auditRows = objectMapper.readTree(audit.body()).path("content");
        assertEquals(1, auditRows.size());
        assertEquals(staffId, auditRows.get(0).path("actorId").asLong());
    }

    @Test
    void moderationCannotBreakActiveClaimsAndClaimDecisionsStayWithStaff() throws Exception {
        long foundReportId = createFound(
                "Compact camera with a strap",
                "Black compact camera in a worn fabric case.",
                "Finder private detail").reportId();
        HttpResponse<String> published = patchJson(
                staff,
                "/api/v1/admin/reports/" + foundReportId + "/moderation",
                fetchCsrf(staff),
                new ModerationRequest("PUBLISHED", "Checked public facts."),
                staffBearer);
        assertEquals(204, published.statusCode(), published.body());

        HttpResponse<String> submitted = postJson(
                claimant,
                "/api/v1/claims",
                fetchCsrf(claimant),
                new ClaimSubmissionRequest(
                        foundReportId,
                        "The camera strap has a hand-stitched brown repair near the buckle.",
                        true,
                        "Moderation claimant"),
                null);
        assertEquals(201, submitted.statusCode(), submitted.body());
        long claimId = objectMapper.readTree(submitted.body()).path("claimId").asLong();

        assertEquals("PUBLISHED", publicationStatus(foundReportId));
        assertEquals("AVAILABLE", foundItemStatus(foundReportId));
        assertEquals(0, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE resource_type = 'CLAIM' AND resource_id = ? AND action_code = 'CLAIM_REVIEWED'
                """,
                Integer.class,
                claimId));

        HttpResponse<String> blockedWhilePending = patchJson(
                staff,
                "/api/v1/admin/reports/" + foundReportId + "/moderation",
                fetchCsrf(staff),
                new ModerationRequest("ARCHIVED", "Attempt to archive with a pending claim."),
                staffBearer);
        assertEquals(409, blockedWhilePending.statusCode(), blockedWhilePending.body());
        assertTrue(blockedWhilePending.body().contains("REPORT_HAS_ACTIVE_CLAIM"));
        assertEquals("PUBLISHED", publicationStatus(foundReportId));

        assertEquals(403, patchJson(
                claimant,
                "/api/v1/admin/claims/" + claimId + "/status",
                fetchCsrf(claimant),
                new ClaimDecisionRequest(ClaimStatus.APPROVED, "Students cannot approve claims."),
                null).statusCode());
        HttpResponse<String> approved = patchJson(
                staff,
                "/api/v1/admin/claims/" + claimId + "/status",
                fetchCsrf(staff),
                new ClaimDecisionRequest(ClaimStatus.APPROVED, "Strap repair matches the submission."),
                staffBearer);
        assertEquals(200, approved.statusCode(), approved.body());
        assertEquals("APPROVED", objectMapper.readTree(approved.body()).path("status").asText());
        assertEquals("RESERVED_FOR_COLLECTION", foundItemStatus(foundReportId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM item_state_history
                WHERE found_report_id = ? AND from_state = 'AVAILABLE' AND to_state = 'RESERVED_FOR_COLLECTION'
                """,
                Integer.class,
                foundReportId));

        HttpResponse<String> claimantClaim = get(claimant, "/api/v1/claims/" + claimId);
        assertEquals(200, claimantClaim.statusCode(), claimantClaim.body());
        JsonNode claimJson = objectMapper.readTree(claimantClaim.body());
        assertEquals("APPROVED", claimJson.path("status").asText());
        assertTrue(claimantClaim.body().contains("Strap repair matches the submission."));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND claim_id = ? AND event_type = 'CLAIM_STATUS_CHANGED'
                """,
                Integer.class,
                claimantId,
                claimId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE actor_id = ? AND action_code = 'CLAIM_REVIEWED'
                  AND resource_type = 'CLAIM' AND resource_id = ?
                """,
                Integer.class,
                staffId,
                claimId));

        HttpResponse<String> blockedAfterApproval = patchJson(
                staff,
                "/api/v1/admin/reports/" + foundReportId + "/moderation",
                fetchCsrf(staff),
                new ModerationRequest("EXPIRED", "Attempt to expire a reserved item."),
                staffBearer);
        assertEquals(409, blockedAfterApproval.statusCode(), blockedAfterApproval.body());
        assertTrue(blockedAfterApproval.body().contains("ITEM_STATE_LOCKED"));
        assertEquals("PUBLISHED", publicationStatus(foundReportId));
        assertEquals("RESERVED_FOR_COLLECTION", foundItemStatus(foundReportId));

        long secondFoundId = createFound(
                "Silver water bottle with stickers",
                "Blue metal water bottle covered in travel stickers.",
                "Finder private bottle detail").reportId();
        assertEquals(204, patchJson(
                staff,
                "/api/v1/admin/reports/" + secondFoundId + "/moderation",
                fetchCsrf(staff),
                new ModerationRequest("PUBLISHED", "Checked public facts."),
                staffBearer).statusCode());
        HttpResponse<String> secondClaimResponse = postJson(
                claimant,
                "/api/v1/claims",
                fetchCsrf(claimant),
                new ClaimSubmissionRequest(secondFoundId, "I cannot describe the stickers on this bottle.", true, "Moderation claimant"),
                null);
        assertEquals(201, secondClaimResponse.statusCode(), secondClaimResponse.body());
        long secondClaimId = objectMapper.readTree(secondClaimResponse.body()).path("claimId").asLong();
        HttpResponse<String> rejected = patchJson(
                staff,
                "/api/v1/admin/claims/" + secondClaimId + "/status",
                fetchCsrf(staff),
                new ClaimDecisionRequest(ClaimStatus.REJECTED, "The evidence does not identify the item."),
                staffBearer);
        assertEquals(200, rejected.statusCode(), rejected.body());
        assertEquals("REJECTED", objectMapper.readTree(rejected.body()).path("status").asText());
        assertEquals("AVAILABLE", foundItemStatus(secondFoundId));

        HttpResponse<String> myClaims = get(claimant, "/api/v1/claims?status=REJECTED");
        assertEquals(200, myClaims.statusCode(), myClaims.body());
        assertTrue(myClaims.body().contains(Long.toString(secondClaimId)));
        assertTrue(myClaims.body().contains("\"status\":\"REJECTED\""));
        HttpResponse<String> rejectedClaimDetail = get(claimant, "/api/v1/claims/" + secondClaimId);
        assertEquals(200, rejectedClaimDetail.statusCode(), rejectedClaimDetail.body());
        assertTrue(rejectedClaimDetail.body().contains("The evidence does not identify the item."));
        assertEquals("REJECTED", objectMapper.readTree(rejectedClaimDetail.body()).path("status").asText());
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND claim_id = ? AND event_type = 'CLAIM_STATUS_CHANGED'
                  AND body LIKE '%rejected%'
                """,
                Integer.class,
                claimantId,
                secondClaimId));
    }

    private OwnedReportResponse createLost(String title, String description, String privateIdentifiers)
            throws Exception {
        HttpResponse<String> response = postJson(
                reporter,
                "/api/v1/reports/lost",
                fetchCsrf(reporter),
                new LostReportRequest(
                        title,
                        description,
                        title.toLowerCase().contains("textbook") ? otherCategoryId : otherCategoryId,
                        null,
                        "North Library entrance",
                        LocalDateTime.now(ZoneOffset.UTC).minusHours(3),
                        privateIdentifiers),
                null);
        assertEquals(201, response.statusCode(), response.body());
        OwnedReportResponse report = objectMapper.readValue(response.body(), OwnedReportResponse.class);
        reportIds.add(report.reportId());
        return report;
    }

    private OwnedReportResponse createFound(String title, String description, String privateIdentifiers)
            throws Exception {
        HttpResponse<String> response = postJson(
                reporter,
                "/api/v1/reports/found",
                fetchCsrf(reporter),
                new FoundReportRequest(
                        title,
                        description,
                        otherCategoryId,
                        null,
                        "North Library entrance",
                        LocalDateTime.now(ZoneOffset.UTC).minusHours(2),
                        "FINDER_HELD",
                        null,
                        privateIdentifiers),
                null);
        assertEquals(201, response.statusCode(), response.body());
        OwnedReportResponse report = objectMapper.readValue(response.body(), OwnedReportResponse.class);
        reportIds.add(report.reportId());
        return report;
    }

    private String publicationStatus(long reportId) {
        return jdbc.queryForObject(
                "SELECT publication_status FROM item_reports WHERE report_id = ?",
                String.class,
                reportId);
    }

    private String foundItemStatus(long reportId) {
        return jdbc.queryForObject(
                "SELECT found_item_status FROM found_report_details WHERE report_id = ?",
                String.class,
                reportId);
    }

    private long createPrivilegedAccount(String label, String role) {
        String email = newEmail(label);
        long userId = users.create(email, passwordEncoder.encode(PASSWORD), "Moderation " + label);
        users.assignRole(userId, "USER", null);
        users.assignRole(userId, role, userId);
        return userId;
    }

    private BrowserSession registerAndLogin(String label) throws Exception {
        String email = newEmail(label);
        BrowserSession session = newBrowser();
        HttpResponse<String> registered = postJson(
                session,
                "/api/v1/auth/register",
                fetchCsrf(session),
                new RegisterRequest(email, "Moderation " + label, PASSWORD),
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

    private HttpResponse<String> get(BrowserSession browser, String path, String bearerToken) throws Exception {
        return send(browser, "GET", path, null, null, bearerToken);
    }

    private HttpResponse<String> postJson(
            BrowserSession browser,
            String path,
            String csrf,
            Object body,
            String bearerToken) throws Exception {
        return send(
                browser,
                "POST",
                path,
                csrf,
                body == null ? null : objectMapper.writeValueAsString(body),
                bearerToken);
    }

    private HttpResponse<String> patchJson(
            BrowserSession browser,
            String path,
            String csrf,
            Object body,
            String bearerToken) throws Exception {
        return send(
                browser,
                "PATCH",
                path,
                csrf,
                objectMapper.writeValueAsString(body),
                bearerToken);
    }

    private HttpResponse<String> send(
            BrowserSession browser,
            String method,
            String path,
            String csrf,
            String body,
            String bearerToken) throws Exception {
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
        if (bearerToken != null) {
            request.header("Authorization", "Bearer " + bearerToken);
        }
        return browser.client().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }

    private String urlEncode(String value) {
        return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8);
    }

    private record BrowserSession(HttpClient client, CookieManager cookies) {
    }
}
