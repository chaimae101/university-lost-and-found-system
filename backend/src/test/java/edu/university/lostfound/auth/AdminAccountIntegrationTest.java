package edu.university.lostfound.auth;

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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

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
class AdminAccountIntegrationTest {

    private static final String PASSWORD = "Account Integration Password 91!";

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

    private String emailPrefix;
    private final List<String> testEmails = new ArrayList<>();
    private BrowserSession administrator;

    @BeforeEach
    void createAdministrator() throws Exception {
        emailPrefix = "account-it-" + UUID.randomUUID();
        testEmails.clear();

        String adminEmail = newEmail("administrator");
        long adminId = users.create(adminEmail, passwordEncoder.encode(PASSWORD), "Account Test Admin");
        users.assignRole(adminId, "USER", null);
        users.assignRole(adminId, "ADMIN", adminId);
        administrator = newBrowser();
        login(administrator, adminEmail);
    }

    @AfterEach
    void removeAccountFixtures() {
        List<Long> userIds = jdbc.queryForList(
                "SELECT user_id FROM users WHERE email LIKE ?",
                Long.class,
                emailPrefix + "%");
        for (Long userId : userIds) {
            jdbc.update("UPDATE users SET verified_by = NULL WHERE verified_by = ?", userId);
            jdbc.update("DELETE FROM notifications WHERE recipient_id = ?", userId);
            jdbc.update("DELETE FROM audit_logs WHERE actor_id = ?", userId);
            jdbc.update("DELETE FROM audit_logs WHERE resource_type = 'USER' AND resource_id = ?", userId);
            jdbc.update("DELETE FROM staff_storage_locations WHERE user_id = ? OR assigned_by = ?", userId, userId);
            jdbc.update("DELETE FROM revoked_tokens WHERE user_id = ?", userId);
            jdbc.update("DELETE FROM user_roles WHERE user_id = ? OR assigned_by = ?", userId, userId);
            jdbc.update(
                    "UPDATE admin_bootstrap_state SET completed_at = NULL, completed_by = NULL WHERE completed_by = ?",
                    userId);
            jdbc.update("UPDATE system_settings SET updated_by = NULL WHERE updated_by = ?", userId);
            jdbc.update("DELETE FROM users WHERE user_id = ?", userId);
        }
    }

    @Test
    void staffGrantAllowsWorkflowAdministrationButNotSensitiveRoutes() throws Exception {
        String candidateEmail = newEmail("staff-candidate");
        long candidateId = createVerifiedAccount(candidateEmail, "Staff Candidate");
        BrowserSession candidate = newBrowser();
        login(candidate, candidateEmail);

        assertEquals(403, get(candidate, "/api/v1/admin/claims").statusCode());
        assertEquals(403, get(candidate, "/api/v1/admin/accounts").statusCode());

        HttpResponse<String> granted = patchJson(
                administrator,
                "/api/v1/admin/accounts/" + candidateId + "/staff",
                fetchCsrf(administrator),
                new StaffRoleRequest(true),
                null);
        assertEquals(200, granted.statusCode(), granted.body());
        assertTrue(granted.body().contains("STAFF"));
        // The role change bumps the account's auth version: the pre-grant JWT is invalid immediately.
        assertEquals(401, get(candidate, "/api/v1/admin/claims").statusCode());

        login(candidate, candidateEmail);
        assertEquals(200, get(candidate, "/api/v1/admin/claims").statusCode());
        assertEquals(200, get(candidate, "/api/v1/admin/reports").statusCode());
        assertEquals(403, get(candidate, "/api/v1/admin/accounts").statusCode());
        assertEquals(403, get(candidate, "/api/v1/admin/analytics/overview").statusCode());
        assertEquals(403, get(candidate, "/api/v1/admin/audit-logs").statusCode());
        assertEquals(403, get(candidate, "/api/v1/admin/matching/settings").statusCode());

        HttpResponse<String> revoked = patchJson(
                administrator,
                "/api/v1/admin/accounts/" + candidateId + "/staff",
                fetchCsrf(administrator),
                new StaffRoleRequest(false),
                null);
        assertEquals(200, revoked.statusCode(), revoked.body());
        assertFalse(revoked.body().contains("STAFF"));
        // Revoking the role also invalidates the existing STAFF session immediately.
        assertEquals(401, get(candidate, "/api/v1/admin/claims").statusCode());

        login(candidate, candidateEmail);
        assertEquals(403, get(candidate, "/api/v1/admin/claims").statusCode());

        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE action_code = 'STAFF_PRIVILEGE_GRANTED' AND resource_id = ?
                """,
                Integer.class,
                candidateId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE action_code = 'STAFF_PRIVILEGE_REVOKED' AND resource_id = ?
                """,
                Integer.class,
                candidateId));
    }

    @Test
    void accountsCanBeSearchedVerifiedSuspendedAndReactivatedWithoutAutoVerification()
            throws Exception {
        String email = newEmail("student");
        String universityId = "IT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        BrowserSession student = newBrowser();
        HttpResponse<String> registered = postJson(
                student,
                "/api/v1/auth/register",
                fetchCsrf(student),
                new RegisterRequest(email, "Account Student", PASSWORD, universityId, "STUDENT", "Software Engineering"),
                null);
        assertEquals(201, registered.statusCode(), registered.body());
        testEmails.add(email);
        assertFalse(registered.body().contains("passwordHash"));
        assertEquals("UNVERIFIED", objectMapper.readTree(registered.body()).path("affiliationStatus").asText());
        assertEquals(universityId, objectMapper.readTree(registered.body()).path("universityId").asText());

        login(student, email);
        BrowserSession duplicateBrowser = newBrowser();
        HttpResponse<String> duplicate = postJson(
                duplicateBrowser,
                "/api/v1/auth/register",
                fetchCsrf(duplicateBrowser),
                new RegisterRequest(newEmail("duplicate"), "Duplicate Student", PASSWORD, universityId, "STUDENT", null),
                null);
        assertEquals(409, duplicate.statusCode(), duplicate.body());
        assertEquals("UNIVERSITY_ID_ALREADY_REGISTERED", objectMapper.readTree(duplicate.body()).path("code").asText());

        JsonNode search = objectMapper.readTree(get(
                administrator,
                "/api/v1/admin/accounts?q=" + universityId).body());
        assertEquals(1, search.path("totalItems").asInt());
        JsonNode account = search.path("content").get(0);
        assertEquals(universityId, account.path("universityId").asText());
        assertEquals("UNVERIFIED", account.path("affiliationStatus").asText());

        HttpResponse<String> verified = patchJson(
                administrator,
                "/api/v1/admin/accounts/" + account.path("userId").asLong() + "/verification",
                fetchCsrf(administrator),
                new AffiliationVerificationRequest("VERIFIED", "Checked against the demonstration roster."),
                null);
        assertEquals(200, verified.statusCode(), verified.body());
        assertEquals("VERIFIED", objectMapper.readTree(verified.body()).path("affiliationStatus").asText());
        assertFalse(objectMapper.readTree(verified.body()).path("verifiedAt").isNull());

        HttpResponse<String> profileAfterVerify = get(student, "/api/v1/users/me");
        assertEquals("VERIFIED", objectMapper.readTree(profileAfterVerify.body()).path("affiliationStatus").asText());
        assertEquals(
                "Checked against the demonstration roster.",
                objectMapper.readTree(profileAfterVerify.body()).path("verificationNote").asText());

        HttpResponse<String> unchangedIdentity = putJson(
                student,
                "/api/v1/users/me",
                fetchCsrf(student),
                new UpdateProfileRequest("Account Student", universityId, "STUDENT", "Software Engineering"),
                null);
        assertEquals(200, unchangedIdentity.statusCode(), unchangedIdentity.body());
        assertEquals("VERIFIED", objectMapper.readTree(unchangedIdentity.body()).path("affiliationStatus").asText());

        HttpResponse<String> changedIdentity = putJson(
                student,
                "/api/v1/users/me",
                fetchCsrf(student),
                new UpdateProfileRequest(
                        "Account Student",
                        "IT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(),
                        "STUDENT",
                        "Software Engineering"),
                null);
        assertEquals(200, changedIdentity.statusCode(), changedIdentity.body());
        assertEquals("UNVERIFIED", objectMapper.readTree(changedIdentity.body()).path("affiliationStatus").asText());
        assertTrue(objectMapper.readTree(changedIdentity.body()).path("verifiedAt").isNull());

        long studentId = objectMapper.readTree(profileAfterVerify.body()).path("userId").asLong();
        HttpResponse<String> suspended = patchJson(
                administrator,
                "/api/v1/admin/accounts/" + studentId + "/status",
                fetchCsrf(administrator),
                new AccountStatusRequest("SUSPENDED", "Demonstration suspension for the account test."),
                null);
        assertEquals(200, suspended.statusCode(), suspended.body());
        assertEquals("SUSPENDED", objectMapper.readTree(suspended.body()).path("accountStatus").asText());
        // A token issued before the suspension stops working immediately.
        assertEquals(401, get(student, "/api/v1/users/me").statusCode());
        assertEquals("SUSPENDED", jdbc.queryForObject(
                "SELECT account_status FROM users WHERE user_id = ?", String.class, studentId));
        BrowserSession suspendedLogin = newBrowser();
        assertEquals(401, postJson(
                suspendedLogin,
                "/api/v1/auth/login",
                fetchCsrf(suspendedLogin),
                new LoginRequest(email, PASSWORD),
                null).statusCode());

        HttpResponse<String> reactivated = patchJson(
                administrator,
                "/api/v1/admin/accounts/" + studentId + "/status",
                fetchCsrf(administrator),
                new AccountStatusRequest("ACTIVE", "Demonstration suspension cleared."),
                null);
        assertEquals(200, reactivated.statusCode(), reactivated.body());
        assertEquals("ACTIVE", objectMapper.readTree(reactivated.body()).path("accountStatus").asText());
        // Reactivation does not revive any pre-suspension token; a fresh login is required.
        assertEquals(401, get(student, "/api/v1/users/me").statusCode());
        BrowserSession reactivatedLogin = newBrowser();
        assertEquals(200, postJson(
                reactivatedLogin,
                "/api/v1/auth/login",
                fetchCsrf(reactivatedLogin),
                new LoginRequest(email, PASSWORD),
                null).statusCode());

        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE action_code = 'AFFILIATION_VERIFIED' AND resource_id = ?
                """,
                Integer.class,
                studentId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE action_code = 'ACCOUNT_SUSPENDED' AND resource_id = ?
                """,
                Integer.class,
                studentId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE action_code = 'ACCOUNT_REACTIVATED' AND resource_id = ?
                """,
                Integer.class,
                studentId));
    }

    private long createVerifiedAccount(String email, String displayName) {
        long userId = users.create(email, passwordEncoder.encode(PASSWORD), displayName);
        users.assignRole(userId, "USER", null);
        testEmails.add(email);
        return userId;
    }

    private void login(BrowserSession browser, String email) throws Exception {
        HttpResponse<String> login = postJson(
                browser,
                "/api/v1/auth/login",
                fetchCsrf(browser),
                new LoginRequest(email, PASSWORD),
                null);
        assertEquals(200, login.statusCode(), login.body());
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
        HttpResponse<String> response = send(browser, "GET", "/api/v1/auth/csrf", null, null);
        assertEquals(204, response.statusCode());
        return browser.cookies().getCookieStore().getCookies().stream()
                .filter(cookie -> "XSRF-TOKEN".equals(cookie.getName()))
                .map(HttpCookie::getValue)
                .findFirst()
                .orElseThrow(() -> new AssertionError("CSRF cookie was not set."));
    }

    private HttpResponse<String> get(BrowserSession browser, String path) throws Exception {
        return send(browser, "GET", path, null, null);
    }

    private HttpResponse<String> postJson(
            BrowserSession browser,
            String path,
            String csrf,
            Object body,
            String bearerToken) throws Exception {
        return send(browser, "POST", path, csrf, objectMapper.writeValueAsString(body));
    }

    private HttpResponse<String> putJson(
            BrowserSession browser,
            String path,
            String csrf,
            Object body,
            String bearerToken) throws Exception {
        return send(browser, "PUT", path, csrf, objectMapper.writeValueAsString(body));
    }

    private HttpResponse<String> patchJson(
            BrowserSession browser,
            String path,
            String csrf,
            Object body,
            String bearerToken) throws Exception {
        return send(browser, "PATCH", path, csrf, objectMapper.writeValueAsString(body));
    }

    private HttpResponse<String> send(
            BrowserSession browser,
            String method,
            String path,
            String csrf,
            String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Accept", "application/json");
        if (body == null) {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            request.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body));
        }
        if (csrf != null) {
            request.header("X-XSRF-TOKEN", csrf);
        }
        return browser.client().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private record BrowserSession(HttpClient client, CookieManager cookies) {
    }
}
