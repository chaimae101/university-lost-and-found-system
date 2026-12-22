package edu.university.lostfound.analytics;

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
import java.time.LocalDate;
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
import edu.university.lostfound.handovers.CompleteHandoverRequest;
import edu.university.lostfound.handovers.CreateHandoverRequest;
import edu.university.lostfound.reports.FoundReportRequest;
import edu.university.lostfound.reports.ModerationRequest;
import edu.university.lostfound.safekeeping.SafekeepingSettingsRequest;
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
class AdminInsightsIntegrationTest {

    private static final String PASSWORD = "Admin Insights Integration Password 74!";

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
    private BrowserSession otherUser;
    private BrowserSession administrator;
    private long reporterId;
    private long claimantId;
    private long administratorId;
    private long categoryId;
    private String adminBearer;
    private long reportId;
    private long claimId;
    private long handoverId;

    @BeforeEach
    void createInsightFixtures() throws Exception {
        emailPrefix = "admin-insights-it-" + UUID.randomUUID();
        testEmails.clear();
        reportIds.clear();

        reporter = registerAndLogin("reporter");
        claimant = registerAndLogin("claimant");
        otherUser = registerAndLogin("other");
        reporterId = userId("reporter");
        claimantId = userId("claimant");
        administrator = createAdministrator();
        categoryId = jdbc.queryForObject(
                "SELECT category_id FROM categories WHERE category_code = 'OTHER'",
                Long.class);

        reportId = createPublishedFoundReport();
        claimId = submitClaim();
        approveClaim();
        handoverId = scheduleHandover();
        completeHandover();
    }

    @AfterEach
    void cleanInsightFixtures() {
        jdbc.update(
                "DELETE FROM audit_logs WHERE resource_type = 'HANDOVER' AND resource_id = ?",
                handoverId);
        jdbc.update("DELETE FROM handover_status_history WHERE handover_id = ?", handoverId);
        jdbc.update("DELETE FROM handover_records WHERE handover_id = ?", handoverId);

        jdbc.update("DELETE FROM notifications WHERE claim_id = ?", claimId);
        jdbc.update(
                "DELETE FROM audit_logs WHERE resource_type = 'CLAIM' AND resource_id = ?",
                claimId);
        jdbc.update("DELETE FROM claimant_responses WHERE claim_id = ?", claimId);
        jdbc.update("DELETE FROM claim_evidence WHERE claim_id = ?", claimId);
        jdbc.update("DELETE FROM claim_status_history WHERE claim_id = ?", claimId);
        jdbc.update("DELETE FROM claim_declarations WHERE claim_id = ?", claimId);
        jdbc.update("DELETE FROM claims WHERE claim_id = ?", claimId);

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
        jdbc.update("DELETE FROM item_reports WHERE report_id = ?", reportId);

        for (String email : testEmails) {
            List<Long> ids = jdbc.queryForList("SELECT user_id FROM users WHERE email = ?", Long.class, email);
            for (Long id : ids) {
                jdbc.update("DELETE FROM notifications WHERE recipient_id = ?", id);
                jdbc.update("DELETE FROM audit_logs WHERE actor_id = ?", id);
                jdbc.update("DELETE FROM revoked_tokens WHERE user_id = ?", id);
                jdbc.update("UPDATE system_settings SET updated_by = NULL WHERE updated_by = ?", id);
                jdbc.update("DELETE FROM user_roles WHERE user_id = ? OR assigned_by = ?", id, id);
                jdbc.update("DELETE FROM users WHERE user_id = ?", id);
            }
        }
    }

    @Test
    void analyticsOverviewBreakdownsAndActivityReflectWorkflowData() throws Exception {
        HttpResponse<String> overviewResponse = get(
                administrator,
                "/api/v1/admin/analytics/overview",
                adminBearer);
        assertEquals(200, overviewResponse.statusCode(), overviewResponse.body());
        JsonNode overview = objectMapper.readTree(overviewResponse.body());
        assertTrue(overview.path("totalUsers").asLong() >= 4);
        assertTrue(overview.path("publishedReports").asLong() >= 1);
        assertTrue(overview.path("foundReports").asLong() >= 1);
        assertTrue(overview.path("approvedClaims").asLong() >= 1);
        assertTrue(overview.path("completedHandovers").asLong() >= 1);
        assertTrue(overview.path("returnedFoundItems").asLong() >= 1);
        assertTrue(overview.path("pendingClaims").isIntegralNumber());
        assertTrue(overview.path("rejectedClaims").isIntegralNumber());
        assertTrue(overview.path("recoveredLostItems").isIntegralNumber());
        assertTrue(overview.path("recoveryRatePercent").isNumber());
        assertTrue(overview.path("averageRecoveryDays").isNull()
                || overview.path("averageRecoveryDays").isNumber());

        JsonNode locations = objectMapper.readTree(get(
                administrator,
                "/api/v1/admin/analytics/reports-by-location",
                adminBearer).body());
        assertTrue(locations.isArray());
        assertTrue(locations.size() >= 10);
        for (JsonNode location : locations) {
            assertFalse(location.path("locationName").asText().isBlank());
            assertTrue(location.path("reportCount").isIntegralNumber());
        }

        JsonNode categories = objectMapper.readTree(get(
                administrator,
                "/api/v1/admin/analytics/reports-by-category",
                adminBearer).body());
        JsonNode categoryRow = null;
        for (JsonNode row : categories) {
            if (row.path("categoryId").asLong() == categoryId) {
                categoryRow = row;
                break;
            }
        }
        assertNotNull(categoryRow);
        assertTrue(categoryRow.path("foundReports").asLong() >= 1);
        assertTrue(categoryRow.path("totalReports").asLong() >= 1);

        JsonNode reportStatuses = objectMapper.readTree(get(
                administrator,
                "/api/v1/admin/analytics/reports-by-status",
                adminBearer).body());
        assertTrue(countForStatus(reportStatuses, "PUBLISHED") >= 1);

        JsonNode claimStatuses = objectMapper.readTree(get(
                administrator,
                "/api/v1/admin/analytics/claims-by-status",
                adminBearer).body());
        assertTrue(countForStatus(claimStatuses, "APPROVED") >= 1);

        JsonNode handoverOutcomes = objectMapper.readTree(get(
                administrator,
                "/api/v1/admin/analytics/handovers-by-outcome",
                adminBearer).body());
        assertTrue(countForStatus(handoverOutcomes, "COMPLETED") >= 1);

        JsonNode activity = objectMapper.readTree(get(
                administrator,
                "/api/v1/admin/analytics/activity?days=7",
                adminBearer).body());
        assertEquals(7, activity.size());
        JsonNode today = activity.get(activity.size() - 1);
        assertEquals(LocalDate.now(ZoneOffset.UTC).toString(), today.path("date").asText());
        assertTrue(today.path("reportsCreated").asLong() >= 1);
        assertTrue(today.path("claimsSubmitted").asLong() >= 1);
        assertTrue(today.path("handoversCompleted").asLong() >= 1);

        assertEquals(400, get(
                administrator,
                "/api/v1/admin/analytics/activity?days=6",
                adminBearer).statusCode());
        assertEquals(400, get(
                administrator,
                "/api/v1/admin/analytics/activity?days=91",
                adminBearer).statusCode());
        assertEquals(403, get(claimant, "/api/v1/admin/analytics/overview").statusCode());
        assertEquals(401, get(anonymous(), "/api/v1/admin/analytics/overview").statusCode());
    }

    @Test
    void safekeepingGuidanceIsAdminOnlyAndAuditable() throws Exception {
        String path = "/api/v1/admin/safekeeping/settings";
        JsonNode current = objectMapper.readTree(get(administrator, path, adminBearer).body());
        String originalGuidance = current.path("valuableGuidance").asText();
        String originalContact = current.path("contactInstructions").asText();
        try {
            HttpResponse<String> updated = send(
                    administrator,
                    "PUT",
                    path,
                    fetchCsrf(administrator),
                    objectMapper.writeValueAsString(new SafekeepingSettingsRequest(
                            "Demonstration valuable-item guidance for the integration test.",
                            "Contact the demonstration property desk before depositing anything valuable.")),
                    adminBearer);
            assertEquals(200, updated.statusCode(), updated.body());
            assertTrue(updated.body().contains("Demonstration valuable-item guidance"));
            assertEquals(1, jdbc.queryForObject(
                    """
                    SELECT COUNT(*) FROM audit_logs
                    WHERE actor_id = ? AND action_code = 'SAFEKEEPING_SETTINGS_UPDATED'
                    """,
                    Integer.class,
                    administratorId));
            assertEquals(403, get(claimant, path).statusCode());
        } finally {
            send(
                    administrator,
                    "PUT",
                    path,
                    fetchCsrf(administrator),
                    objectMapper.writeValueAsString(new SafekeepingSettingsRequest(
                            originalGuidance, originalContact)),
                    adminBearer);
        }
    }

    @Test
    void auditHistoryIsAdminOnlyFilterableAndShowsActors() throws Exception {
        HttpResponse<String> reportLogsResponse = get(
                administrator,
                "/api/v1/admin/audit-logs?actionCode=REPORT_CREATED&resourceType=REPORT&resourceId="
                        + reportId,
                adminBearer);
        assertEquals(200, reportLogsResponse.statusCode(), reportLogsResponse.body());
        JsonNode reportLogs = objectMapper.readTree(reportLogsResponse.body());
        assertTrue(reportLogs.path("totalItems").asInt() >= 1);
        JsonNode reportLog = reportLogs.path("content").get(0);
        assertEquals("REPORT_CREATED", reportLog.path("actionCode").asText());
        assertEquals("REPORT", reportLog.path("resourceType").asText());
        assertEquals(reportId, reportLog.path("resourceId").asLong());
        assertEquals(reporterId, reportLog.path("actorId").asLong());
        assertEquals("Admin Insights reporter", reportLog.path("actorDisplayName").asText());
        assertTrue(reportLog.path("eventSummary").asText().contains("report"));

        HttpResponse<String> claimLogsResponse = get(
                administrator,
                "/api/v1/admin/audit-logs?resourceType=CLAIM&resourceId=" + claimId,
                adminBearer);
        assertEquals(200, claimLogsResponse.statusCode(), claimLogsResponse.body());
        JsonNode claimLogs = objectMapper.readTree(claimLogsResponse.body());
        assertTrue(claimLogs.path("totalItems").asInt() >= 2);
        List<String> actions = new ArrayList<>();
        for (JsonNode entry : claimLogs.path("content")) {
            actions.add(entry.path("actionCode").asText());
        }
        assertTrue(actions.contains("CLAIM_SUBMITTED"));
        assertTrue(actions.contains("CLAIM_REVIEWED"));

        HttpResponse<String> adminOnly = get(
                administrator,
                "/api/v1/admin/audit-logs?actorId=" + administratorId,
                adminBearer);
        assertEquals(200, adminOnly.statusCode(), adminOnly.body());
        JsonNode adminLogs = objectMapper.readTree(adminOnly.body());
        assertTrue(adminLogs.path("totalItems").asInt() >= 2);
        for (JsonNode entry : adminLogs.path("content")) {
            assertEquals(administratorId, entry.path("actorId").asLong());
        }

        String tomorrow = LocalDate.now(ZoneOffset.UTC).plusDays(1).toString();
        HttpResponse<String> futureLogs = get(
                administrator,
                "/api/v1/admin/audit-logs?from=" + tomorrow + "&to=" + tomorrow,
                adminBearer);
        assertEquals(200, futureLogs.statusCode(), futureLogs.body());
        assertEquals(0, objectMapper.readTree(futureLogs.body()).path("totalItems").asInt());

        assertEquals(400, get(
                administrator,
                "/api/v1/admin/audit-logs?from=2026-12-12&to=2026-12-11",
                adminBearer).statusCode());
        assertEquals(400, get(
                administrator,
                "/api/v1/admin/audit-logs?size=51",
                adminBearer).statusCode());
        assertEquals(403, get(claimant, "/api/v1/admin/audit-logs").statusCode());
        assertEquals(401, get(anonymous(), "/api/v1/admin/audit-logs").statusCode());
    }

    private long countForStatus(JsonNode rows, String status) {
        for (JsonNode row : rows) {
            if (status.equals(row.path("status").asText())
                    || status.equals(row.path("outcome").asText())) {
                return row.path("count").asLong();
            }
        }
        return 0;
    }

    private long createPublishedFoundReport() throws Exception {
        HttpResponse<String> created = postJson(
                reporter,
                "/api/v1/reports/found",
                fetchCsrf(reporter),
                new FoundReportRequest(
                        "Insights test found item",
                        "Synthetic report for analytics and audit integration tests.",
                        categoryId,
                        null,
                        "Main campus property desk",
                        LocalDateTime.now(ZoneOffset.UTC).minusHours(2),
                        "FINDER_HELD",
                        null,
                        "PRIVATE_INSIGHTS_IDENTIFIER"),
                null);
        assertEquals(201, created.statusCode(), created.body());
        long createdReportId = objectMapper.readTree(created.body()).path("reportId").asLong();
        reportIds.add(createdReportId);
        HttpResponse<String> published = patchJson(
                administrator,
                "/api/v1/admin/reports/" + createdReportId + "/moderation",
                fetchCsrf(administrator),
                new ModerationRequest("PUBLISHED", "Synthetic insights report."),
                adminBearer);
        assertEquals(204, published.statusCode(), published.body());
        return createdReportId;
    }

    private long submitClaim() throws Exception {
        HttpResponse<String> response = postJson(
                claimant,
                "/api/v1/claims",
                fetchCsrf(claimant),
                new ClaimSubmissionRequest(reportId, "The claimant knows the synthetic identifying mark.", true, "Admin Insights claimant"),
                null);
        assertEquals(201, response.statusCode(), response.body());
        return objectMapper.readTree(response.body()).path("claimId").asLong();
    }

    private void approveClaim() throws Exception {
        HttpResponse<String> response = patchJson(
                administrator,
                "/api/v1/admin/claims/" + claimId + "/status",
                fetchCsrf(administrator),
                new ClaimDecisionRequest(ClaimStatus.APPROVED, "Synthetic ownership verified."),
                adminBearer);
        assertEquals(200, response.statusCode(), response.body());
    }

    private long scheduleHandover() throws Exception {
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

    private void completeHandover() throws Exception {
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
        long userId = users.create(email, passwordEncoder.encode(PASSWORD), "Admin Insights admin");
        users.assignRole(userId, "USER", null);
        users.assignRole(userId, "ADMIN", userId);
        AuthUser user = users.findById(userId).orElseThrow();
        administratorId = userId;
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
                new RegisterRequest(email, "Admin Insights " + label, PASSWORD),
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
