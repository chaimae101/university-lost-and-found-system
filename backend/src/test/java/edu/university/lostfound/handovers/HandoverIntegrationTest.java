package edu.university.lostfound.handovers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import edu.university.lostfound.auth.AuthUser;
import edu.university.lostfound.auth.LoginRequest;
import edu.university.lostfound.auth.RegisterRequest;
import edu.university.lostfound.auth.UserRepository;
import edu.university.lostfound.claims.ClaimDecisionRequest;
import edu.university.lostfound.claims.ClaimStatus;
import edu.university.lostfound.claims.ClaimSubmissionRequest;
import edu.university.lostfound.reports.FoundReportRequest;
import edu.university.lostfound.reports.ModerationRequest;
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
class HandoverIntegrationTest {

    private static final String PASSWORD = "Handover Integration Password 52!";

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
    private BrowserSession secondAdministrator;
    private long reporterId;
    private long claimantId;
    private long administratorId;
    private long secondAdministratorId;
    private long categoryId;
    private String administratorBearer;
    private String secondAdministratorBearer;

    @BeforeEach
    void createHandoverActors() throws Exception {
        emailPrefix = "handover-it-" + UUID.randomUUID();
        testEmails.clear();
        reportIds.clear();

        reporter = registerAndLogin("reporter");
        claimant = registerAndLogin("claimant");
        otherUser = registerAndLogin("other");
        reporterId = userId("reporter");
        claimantId = userId("claimant");

        administrator = createAdministrator("admin");
        secondAdministrator = createAdministrator("admin-two");

        categoryId = jdbc.queryForObject(
                "SELECT category_id FROM categories WHERE category_code = 'OTHER'",
                Long.class);
    }

    @AfterEach
    void cleanHandoverFixtures() {
        for (Long reportId : reportIds) {
            List<Long> handoverIds = jdbc.queryForList(
                    "SELECT handover_id FROM handover_records WHERE found_report_id = ?",
                    Long.class,
                    reportId);
            for (Long handoverId : handoverIds) {
                jdbc.update(
                        "DELETE FROM audit_logs WHERE resource_type = 'HANDOVER' AND resource_id = ?",
                        handoverId);
                jdbc.update("DELETE FROM handover_status_history WHERE handover_id = ?", handoverId);
                jdbc.update("DELETE FROM handover_records WHERE handover_id = ?", handoverId);
            }

            List<Long> matchIds = jdbc.queryForList(
                    "SELECT suggestion_id FROM match_suggestions WHERE lost_report_id = ? OR found_report_id = ?",
                    Long.class,
                    reportId,
                    reportId);
            for (Long matchId : matchIds) {
                jdbc.update("DELETE FROM notifications WHERE suggestion_id = ?", matchId);
                jdbc.update("DELETE FROM match_review_history WHERE suggestion_id = ?", matchId);
                jdbc.update("DELETE FROM match_factors WHERE suggestion_id = ?", matchId);
                jdbc.update("DELETE FROM match_dismissals WHERE suggestion_id = ?", matchId);
                jdbc.update("DELETE FROM match_suggestions WHERE suggestion_id = ?", matchId);
            }

            List<Long> claimIds = jdbc.queryForList(
                    "SELECT claim_id FROM claims WHERE found_report_id = ?",
                    Long.class,
                    reportId);
            for (Long claimId : claimIds) {
                jdbc.update(
                        "DELETE FROM audit_logs WHERE resource_type = 'CLAIM' AND resource_id = ?",
                        claimId);
                jdbc.update("DELETE FROM notifications WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM claimant_responses WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM claim_evidence WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM claim_status_history WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM claim_declarations WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM claims WHERE claim_id = ?", claimId);
            }
            jdbc.update(
                    "DELETE FROM audit_logs WHERE resource_type IN ('REPORT', 'SAFEKEEPING') AND resource_id = ?",
                    reportId);
            jdbc.update("DELETE FROM notifications WHERE report_id = ?", reportId);
            jdbc.update("DELETE FROM custody_events WHERE found_report_id = ?", reportId);
            jdbc.update("DELETE FROM item_state_history WHERE found_report_id = ?", reportId);
            jdbc.update("DELETE FROM report_status_history WHERE report_id = ?", reportId);
            jdbc.update("DELETE FROM found_report_details WHERE report_id = ?", reportId);
            jdbc.update("DELETE FROM item_reports WHERE report_id = ?", reportId);
        }
        jdbc.update(
                "DELETE FROM audit_logs WHERE resource_type = 'MATCH_SETTINGS' AND actor_id IN (SELECT user_id FROM users WHERE email LIKE ?)",
                emailPrefix + "-%");
        for (String email : testEmails) {
            List<Long> ids = jdbc.queryForList("SELECT user_id FROM users WHERE email = ?", Long.class, email);
            for (Long id : ids) {
                jdbc.update("DELETE FROM audit_logs WHERE actor_id = ?", id);
                jdbc.update("DELETE FROM revoked_tokens WHERE user_id = ?", id);
                jdbc.update("DELETE FROM user_roles WHERE user_id = ? OR assigned_by = ?", id, id);
                jdbc.update("DELETE FROM users WHERE user_id = ?", id);
            }
        }
    }

    @Test
    void claimantSeesOwnScheduledAndCompletedHandoverAndReturnIsRecordedAtomically() throws Exception {
        long reportId = createPublishedFoundReport();
        long claimId = createApprovedClaim(claimant, claimantId, reportId, administrator, administratorBearer);

        HttpResponse<String> scheduled = postJson(
                administrator,
                "/api/v1/admin/handovers",
                fetchCsrf(administrator),
                new CreateHandoverRequest(
                        claimId,
                        LocalDateTime.now(ZoneOffset.UTC).plusHours(2),
                        "Collect from the designated campus desk."),
                administratorBearer);
        assertEquals(201, scheduled.statusCode(), scheduled.body());
        JsonNode scheduleJson = objectMapper.readTree(scheduled.body());
        long handoverId = scheduleJson.path("handoverId").asLong();
        assertEquals("SCHEDULED", scheduleJson.path("outcome").asText());
        assertEquals(1, scheduleJson.path("history").size());

        HttpResponse<String> claimantList = get(claimant, "/api/v1/handovers/mine?outcome=SCHEDULED");
        assertEquals(200, claimantList.statusCode(), claimantList.body());
        assertTrue(claimantList.body().contains(Long.toString(handoverId)));
        assertEquals(404, get(otherUser, "/api/v1/handovers/" + handoverId).statusCode());
        assertEquals(403, get(claimant, "/api/v1/admin/handovers").statusCode());

        LocalDateTime recordedAt = scheduleJson.path("createdAt").isMissingNode()
                ? LocalDateTime.now(ZoneOffset.UTC).minusSeconds(1)
                : objectMapper.treeToValue(scheduleJson.path("createdAt"), LocalDateTime.class)
                        .plusNanos(1_000);
        HttpResponse<String> completed = patchJson(
                secondAdministrator,
                "/api/v1/admin/handovers/" + handoverId + "/complete",
                fetchCsrf(secondAdministrator),
                new CompleteHandoverRequest(recordedAt, "The claimant received and acknowledged the item."),
                secondAdministratorBearer);
        assertEquals(200, completed.statusCode(), completed.body());
        JsonNode completedJson = objectMapper.readTree(completed.body());
        assertEquals("COMPLETED", completedJson.path("outcome").asText());
        assertEquals(2, completedJson.path("history").size());
        assertTrue(completedJson.path("history").get(1).path("reason").asText().contains("acknowledged"));
        assertEquals("RETURNED", jdbc.queryForObject(
                "SELECT found_item_status FROM found_report_details WHERE report_id = ?",
                String.class,
                reportId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM item_state_history
                WHERE found_report_id = ? AND from_state = 'RESERVED_FOR_COLLECTION'
                  AND to_state = 'RETURNED'
                """,
                Integer.class,
                reportId));
        assertEquals("COLLECTED", jdbc.queryForObject(
                """
                SELECT event_type FROM custody_events
                WHERE found_report_id = ?
                ORDER BY occurred_at DESC, custody_event_id DESC LIMIT 1
                """,
                String.class,
                reportId));
        assertEquals(claimantId, jdbc.queryForObject(
                """
                SELECT custodian_user_id FROM custody_events
                WHERE found_report_id = ? AND event_type = 'COLLECTED'
                ORDER BY custody_event_id DESC LIMIT 1
                """,
                Long.class,
                reportId));
        assertEquals(200, get(claimant, "/api/v1/handovers/" + handoverId).statusCode());
        assertEquals(404, get(otherUser, "/api/v1/handovers/" + handoverId).statusCode());
    }

    @Test
    void rejectsUnapprovedClaimsAndUnauthorizedHandoverActions() throws Exception {
        long reportId = createPublishedFoundReport();
        HttpResponse<String> claimResponse = postJson(
                claimant,
                "/api/v1/claims",
                fetchCsrf(claimant),
                new ClaimSubmissionRequest(reportId, "The item has an identifying scratch on its back.", true, "Handover claimant"),
                null);
        assertEquals(201, claimResponse.statusCode(), claimResponse.body());
        long claimId = objectMapper.readTree(claimResponse.body()).path("claimId").asLong();

        assertEquals(409, postJson(
                administrator,
                "/api/v1/admin/handovers",
                fetchCsrf(administrator),
                new CreateHandoverRequest(
                        claimId,
                        LocalDateTime.now(ZoneOffset.UTC).plusHours(1),
                        "Pending claims cannot be collected."),
                administratorBearer).statusCode());
        assertEquals(403, postJson(
                claimant,
                "/api/v1/admin/handovers",
                fetchCsrf(claimant),
                new CreateHandoverRequest(
                        claimId,
                        LocalDateTime.now(ZoneOffset.UTC).plusHours(1),
                        "A claimant is not an administrator."),
                null).statusCode());

        assertEquals(200, patchJson(
                administrator,
                "/api/v1/admin/claims/" + claimId + "/status",
                fetchCsrf(administrator),
                new ClaimDecisionRequest(ClaimStatus.REJECTED, "Synthetic invalid handover fixture."),
                administratorBearer).statusCode());
        assertEquals(409, postJson(
                administrator,
                "/api/v1/admin/handovers",
                fetchCsrf(administrator),
                new CreateHandoverRequest(
                        claimId,
                        LocalDateTime.now(ZoneOffset.UTC).plusHours(1),
                        "Rejected claims cannot be collected."),
                administratorBearer).statusCode());
    }

    @Test
    void concurrentSchedulesForOneItemHaveOnlyOneWinner() throws Exception {
        long reportId = createPublishedFoundReport();
        long claimId = createApprovedClaim(claimant, claimantId, reportId, administrator, administratorBearer);
        BrowserSession firstAdmin = newBrowser();
        BrowserSession secondAdmin = newBrowser();
        String firstCsrf = fetchCsrf(firstAdmin);
        String secondCsrf = fetchCsrf(secondAdmin);
        CyclicBarrier start = new CyclicBarrier(2);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            Callable<HttpResponse<String>> firstAttempt = () -> {
                try {
                    start.await(10, TimeUnit.SECONDS);
                } catch (Exception exception) {
                    throw new IllegalStateException("Concurrent handover test failed to synchronize.", exception);
                }
                return postJson(
                        firstAdmin,
                        "/api/v1/admin/handovers",
                        firstCsrf,
                        new CreateHandoverRequest(
                                claimId,
                                LocalDateTime.now(ZoneOffset.UTC).plusHours(3),
                                "Concurrent scheduling test."),
                        administratorBearer);
            };
            Callable<HttpResponse<String>> secondAttempt = () -> {
                try {
                    start.await(10, TimeUnit.SECONDS);
                } catch (Exception exception) {
                    throw new IllegalStateException("Concurrent handover test failed to synchronize.", exception);
                }
                return postJson(
                        secondAdmin,
                        "/api/v1/admin/handovers",
                        secondCsrf,
                        new CreateHandoverRequest(
                                claimId,
                                LocalDateTime.now(ZoneOffset.UTC).plusHours(3),
                                "Concurrent scheduling test."),
                        administratorBearer);
            };
            Future<HttpResponse<String>> first = workers.submit(firstAttempt);
            Future<HttpResponse<String>> second = workers.submit(secondAttempt);
            List<HttpResponse<String>> schedules =
                    List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
            assertEquals(1L, schedules.stream().filter(response -> response.statusCode() == 201).count());
            assertEquals(1L, schedules.stream().filter(response -> response.statusCode() == 409).count());
            assertEquals(1, jdbc.queryForObject(
                    """
                    SELECT COUNT(*) FROM handover_records
                    WHERE found_report_id = ? AND outcome = 'SCHEDULED'
                    """,
                    Integer.class,
                    reportId));

            HttpResponse<String> created = schedules.stream()
                    .filter(response -> response.statusCode() == 201)
                    .findFirst()
                    .orElseThrow();
            JsonNode createdJson = objectMapper.readTree(created.body());
            long handoverId = createdJson.path("handoverId").asLong();
            LocalDateTime completedAt = objectMapper.treeToValue(
                    createdJson.path("createdAt"),
                    LocalDateTime.class).plusNanos(1_000);
            String firstCompletionCsrf = fetchCsrf(firstAdmin);
            String secondCompletionCsrf = fetchCsrf(secondAdmin);
            CyclicBarrier completionStart = new CyclicBarrier(2);
            Callable<Integer> firstCompletion = () -> {
                await(completionStart);
                return patchJson(
                        firstAdmin,
                        "/api/v1/admin/handovers/" + handoverId + "/complete",
                        firstCompletionCsrf,
                        new CompleteHandoverRequest(completedAt, "Concurrent completion test."),
                        administratorBearer).statusCode();
            };
            Callable<Integer> secondCompletion = () -> {
                await(completionStart);
                return patchJson(
                        secondAdmin,
                        "/api/v1/admin/handovers/" + handoverId + "/complete",
                        secondCompletionCsrf,
                        new CompleteHandoverRequest(completedAt, "Concurrent completion test."),
                        administratorBearer).statusCode();
            };
            Future<Integer> firstComplete = workers.submit(firstCompletion);
            Future<Integer> secondComplete = workers.submit(secondCompletion);
            List<Integer> completionStatuses = List.of(
                    firstComplete.get(30, TimeUnit.SECONDS),
                    secondComplete.get(30, TimeUnit.SECONDS));
            assertEquals(1L, completionStatuses.stream().filter(status -> status == 200).count());
            assertEquals(1L, completionStatuses.stream().filter(status -> status == 409).count());
            assertEquals("RETURNED", jdbc.queryForObject(
                    "SELECT found_item_status FROM found_report_details WHERE report_id = ?",
                    String.class,
                    reportId));
            assertEquals(1, jdbc.queryForObject(
                    """
                    SELECT COUNT(*) FROM handover_records
                    WHERE found_report_id = ? AND outcome = 'COMPLETED'
                    """,
                    Integer.class,
                    reportId));
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM custody_events WHERE found_report_id = ? AND event_type = 'COLLECTED'",
                    Integer.class,
                    reportId));
        } finally {
            workers.shutdownNow();
        }
    }

    @Test
    void cancelledAppointmentKeepsReservationAndCanBeRescheduled() throws Exception {
        long reportId = createPublishedFoundReport();
        long claimId = createApprovedClaim(claimant, claimantId, reportId, administrator, administratorBearer);
        long firstHandover = createHandover(claimId);

        HttpResponse<String> cancelled = patchJson(
                administrator,
                "/api/v1/admin/handovers/" + firstHandover + "/cancel",
                fetchCsrf(administrator),
                new CancelHandoverRequest("The claimant requested a new appointment time."),
                administratorBearer);
        assertEquals(200, cancelled.statusCode(), cancelled.body());
        assertTrue(cancelled.body().contains("\"outcome\":\"CANCELLED\""));
        assertEquals("RESERVED_FOR_COLLECTION", jdbc.queryForObject(
                "SELECT found_item_status FROM found_report_details WHERE report_id = ?",
                String.class,
                reportId));

        long secondHandover = createHandover(claimId);
        assertTrue(secondHandover != firstHandover);
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM handover_records
                WHERE found_report_id = ? AND outcome = 'SCHEDULED'
                """,
                Integer.class,
                reportId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM handover_status_history
                WHERE handover_id = ? AND from_outcome = 'SCHEDULED' AND to_outcome = 'CANCELLED'
                """,
                Integer.class,
                firstHandover));
        assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM handover_records WHERE found_report_id = ?",
                Integer.class,
                reportId));
    }

    @Test
    void claimantAdministratorCannotInitiateOrConfirmTheirOwnHandover() throws Exception {
        long reportId = createPublishedFoundReport();
        long claimId = createApprovedClaim(
                administrator,
                administratorId,
                reportId,
                secondAdministrator,
                secondAdministratorBearer);

        assertEquals(403, postJson(
                administrator,
                "/api/v1/admin/handovers",
                fetchCsrf(administrator),
                new CreateHandoverRequest(
                        claimId,
                        LocalDateTime.now(ZoneOffset.UTC).plusHours(1),
                        "An admin claimant cannot initiate this handover."),
                administratorBearer).statusCode());

        long handoverId = createHandover(
                claimId,
                secondAdministrator,
                secondAdministratorBearer);
        JsonNode scheduled = objectMapper.readTree(get(
                secondAdministrator,
                "/api/v1/admin/handovers/" + handoverId,
                secondAdministratorBearer).body());
        LocalDateTime completedAt = objectMapper.treeToValue(
                scheduled.path("createdAt"),
                LocalDateTime.class).plusNanos(1_000);
        assertEquals(403, patchJson(
                administrator,
                "/api/v1/admin/handovers/" + handoverId + "/complete",
                fetchCsrf(administrator),
                new CompleteHandoverRequest(
                        completedAt,
                        "An admin claimant cannot confirm collection."),
                administratorBearer).statusCode());

        assertEquals(200, patchJson(
                secondAdministrator,
                "/api/v1/admin/handovers/" + handoverId + "/complete",
                fetchCsrf(secondAdministrator),
                new CompleteHandoverRequest(
                        completedAt,
                        "A different administrator confirmed collection."),
                secondAdministratorBearer).statusCode());
    }

    private long createPublishedFoundReport() throws Exception {
        HttpResponse<String> created = postJson(
                reporter,
                "/api/v1/reports/found",
                fetchCsrf(reporter),
                new FoundReportRequest(
                        "Handover test found item",
                        "Synthetic report for physical collection workflow tests.",
                        categoryId,
                        null,
                        "Main campus property desk",
                        LocalDateTime.now(ZoneOffset.UTC).minusHours(2),
                        "FINDER_HELD",
                        null,
                        "Private synthetic identifying mark."),
                null);
        assertEquals(201, created.statusCode(), created.body());
        long reportId = objectMapper.readTree(created.body()).path("reportId").asLong();
        reportIds.add(reportId);
        HttpResponse<String> published = patchJson(
                administrator,
                "/api/v1/admin/reports/" + reportId + "/moderation",
                fetchCsrf(administrator),
                new ModerationRequest("PUBLISHED", "Synthetic handover report."),
                administratorBearer);
        assertEquals(204, published.statusCode(), published.body());
        return reportId;
    }

    private long createApprovedClaim(
            BrowserSession claimBrowser,
            long claimUserId,
            long reportId,
            BrowserSession reviewer,
            String reviewerBearer) throws Exception {
        String claimBearer = claimBrowser == administrator ? administratorBearer
                : claimBrowser == secondAdministrator ? secondAdministratorBearer : null;
        String displayName = objectMapper.readTree(get(claimBrowser, "/api/v1/users/me", claimBearer).body())
                .path("displayName").asText();
        HttpResponse<String> claim = postJson(
                claimBrowser,
                "/api/v1/claims",
                fetchCsrf(claimBrowser),
                new ClaimSubmissionRequest(
                        reportId,
                        "The item has a distinctive mark known to the claimant.",
                        true,
                        displayName),
                claimBearer);
        assertEquals(201, claim.statusCode(), claim.body());
        long claimId = objectMapper.readTree(claim.body()).path("claimId").asLong();
        HttpResponse<String> approved = patchJson(
                reviewer,
                "/api/v1/admin/claims/" + claimId + "/status",
                fetchCsrf(reviewer),
                new ClaimDecisionRequest(ClaimStatus.APPROVED, "Synthetic ownership verified for handover test."),
                reviewerBearer);
        assertEquals(200, approved.statusCode(), approved.body());
        assertEquals("RESERVED_FOR_COLLECTION", jdbc.queryForObject(
                "SELECT found_item_status FROM found_report_details WHERE report_id = ?",
                String.class,
                reportId));
        return claimId;
    }

    private long createHandover(long claimId) throws Exception {
        return createHandover(claimId, administrator, administratorBearer);
    }

    private long createHandover(long claimId, BrowserSession admin, String bearer) throws Exception {
        HttpResponse<String> response = postJson(
                admin,
                "/api/v1/admin/handovers",
                fetchCsrf(admin),
                new CreateHandoverRequest(
                        claimId,
                        LocalDateTime.now(ZoneOffset.UTC).plusHours(2),
                        "Collect at the campus property desk."),
                bearer);
        assertEquals(201, response.statusCode(), response.body());
        return objectMapper.readTree(response.body()).path("handoverId").asLong();
    }

    private BrowserSession createAdministrator(String label) throws Exception {
        String email = newEmail(label);
        long userId = users.create(email, passwordEncoder.encode(PASSWORD), "Handover " + label);
        users.assignRole(userId, "USER", null);
        users.assignRole(userId, "ADMIN", userId);
        AuthUser user = users.findById(userId).orElseThrow();
        String bearer = jwtTokens.issue(user).value();
        BrowserSession session = newBrowser();
        fetchCsrf(session);
        if ("admin".equals(label)) {
            administratorId = userId;
            administratorBearer = bearer;
        } else {
            secondAdministratorId = userId;
            secondAdministratorBearer = bearer;
        }
        return session;
    }

    private BrowserSession registerAndLogin(String label) throws Exception {
        String email = newEmail(label);
        BrowserSession session = newBrowser();
        HttpResponse<String> registered = postJson(
                session,
                "/api/v1/auth/register",
                fetchCsrf(session),
                new RegisterRequest(email, "Handover " + label, PASSWORD),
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
        return users.findByEmail(emailPrefix + "-" + label + "@example.test").orElseThrow().userId();
    }

    private String newEmail(String label) {
        String email = emailPrefix + "-" + label + "@example.test";
        testEmails.add(email);
        return email;
    }

    private void await(CyclicBarrier barrier) {
        try {
            barrier.await(10, TimeUnit.SECONDS);
        } catch (Exception exception) {
            throw new IllegalStateException("Concurrent handover test failed to synchronize.", exception);
        }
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
        return send(browser, "POST", path, csrf, body == null ? null : objectMapper.writeValueAsString(body), bearer);
    }

    private HttpResponse<String> patchJson(
            BrowserSession browser,
            String path,
            String csrf,
            Object body,
            String bearer) throws Exception {
        return send(browser, "PATCH", path, csrf, objectMapper.writeValueAsString(body), bearer);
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
