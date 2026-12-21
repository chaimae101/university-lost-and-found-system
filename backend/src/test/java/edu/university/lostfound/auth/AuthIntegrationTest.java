package edu.university.lostfound.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpClient;
import java.time.Instant;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuthIntegrationTest {

    private static final String PASSWORD = "Correct Horse Battery 59!";

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Value("${app.bootstrap.secret}")
    private String bootstrapSecret;

    private String emailPrefix;
    private final List<String> testEmails = new ArrayList<>();

    @BeforeEach
    void startTestScope() {
        emailPrefix = "auth-it-" + UUID.randomUUID();
        testEmails.clear();
    }

    @AfterEach
    void removeTestAccounts() {
        for (String email : testEmails) {
            List<Long> userIds = jdbc.queryForList(
                    "SELECT user_id FROM users WHERE email = ?",
                    Long.class,
                    email);
            for (Long userId : userIds) {
                jdbc.update("DELETE FROM revoked_tokens WHERE user_id = ?", userId);
                jdbc.update(
                        "DELETE FROM audit_logs WHERE resource_type = 'USER' AND resource_id = ?",
                        userId);
                jdbc.update(
                        """
                        UPDATE admin_bootstrap_state
                        SET completed_at = NULL, completed_by = NULL
                        WHERE singleton_id = 1 AND completed_by = ?
                        """,
                        userId);
                jdbc.update(
                        "DELETE FROM user_roles WHERE user_id = ? OR assigned_by = ?",
                        userId,
                        userId);
                jdbc.update("DELETE FROM users WHERE user_id = ?", userId);
            }
        }
    }

    @Test
    void registrationStoresBcryptHashAndRejectsDuplicateEmail() throws Exception {
        String email = newEmail("registration");
        BrowserSession browser = newBrowser();
        String csrf = fetchCsrf(browser);

        HttpResponse<String> created = postJson(
                browser,
                "/api/v1/auth/register",
                csrf,
                registrationBody(email, PASSWORD),
                null);

        assertEquals(201, created.statusCode(), created.body());
        assertTrue(created.body().contains(email));
        assertFalse(created.body().contains("password_hash"));
        assertFalse(created.body().contains(PASSWORD));

        String passwordHash = jdbc.queryForObject(
                "SELECT password_hash FROM users WHERE email = ?",
                String.class,
                email);
        assertNotNull(passwordHash);
        assertTrue(passwordHash.startsWith("$2"));
        assertTrue(passwordEncoder.matches(PASSWORD, passwordHash));
        assertEquals(List.of("USER"), jdbc.queryForList(
                """
                SELECT r.role_code FROM roles r
                JOIN user_roles ur ON ur.role_id = r.role_id
                JOIN users u ON u.user_id = ur.user_id
                WHERE u.email = ?
                """,
                String.class,
                email));

        HttpResponse<String> duplicate = postJson(
                browser,
                "/api/v1/auth/register",
                csrf,
                registrationBody(email, PASSWORD),
                null);
        assertEquals(409, duplicate.statusCode());
        assertFalse(duplicate.body().contains("password_hash"));
    }

    @Test
    void registrationRejectsMalformedEmailWeakAndOverlongPasswords() throws Exception {
        BrowserSession browser = newBrowser();
        String csrf = fetchCsrf(browser);

        HttpResponse<String> malformedEmail = postJson(
                browser,
                "/api/v1/auth/register",
                csrf,
                """
                {"email":"not-an-email","displayName":"Test User","password":"Correct Horse Battery 59!"}
                """,
                null);
        assertEquals(400, malformedEmail.statusCode());

        HttpResponse<String> weakPassword = postJson(
                browser,
                "/api/v1/auth/register",
                csrf,
                registrationBody(newEmail("weak"), "short"),
                null);
        assertEquals(400, weakPassword.statusCode());

        HttpResponse<String> overlongUtf8Password = postJson(
                browser,
                "/api/v1/auth/register",
                csrf,
                registrationBody(newEmail("long"), "é".repeat(40)),
                null);
        assertEquals(400, overlongUtf8Password.statusCode());
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE email LIKE ?",
                Integer.class,
                emailPrefix + "%"));
    }

    @Test
    void stateChangingRequestsRequireCsrfToken() throws Exception {
        BrowserSession browser = newBrowser();
        HttpResponse<String> missingCsrf = send(
                browser,
                "POST",
                "/api/v1/auth/register",
                null,
                registrationBody(newEmail("csrf"), PASSWORD),
                null);

        assertEquals(403, missingCsrf.statusCode());
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE email LIKE ?",
                Integer.class,
                emailPrefix + "%"));
    }

    @Test
    void authenticatedCookieMutationsAlsoRequireCsrfToken() throws Exception {
        String email = newEmail("authenticated-csrf");
        BrowserSession browser = newBrowser();
        String csrf = fetchCsrf(browser);
        assertEquals(
                201,
                postJson(browser, "/api/v1/auth/register", csrf, registrationBody(email, PASSWORD), null).statusCode());
        csrf = fetchCsrf(browser);
        assertEquals(
                200,
                postJson(browser, "/api/v1/auth/login", csrf, loginBody(email, PASSWORD), null).statusCode());

        HttpResponse<String> missing = send(
                browser,
                "POST",
                "/api/v1/reports/lost",
                null,
                """
                {"title":"x","publicDescription":"x","categoryId":1,
                 "eventLocationDescription":"x","occurredAt":"2026-12-01T10:00:00"}
                """,
                null);
        assertEquals(403, missing.statusCode(), missing.body());

        HttpResponse<String> wrong = send(
                browser,
                "PUT",
                "/api/v1/users/me",
                "not-the-csrf-token",
                """
                {"displayName":"Changed By Forgery","universityId":null,
                 "affiliationType":"STUDENT","department":null}
                """,
                null);
        assertEquals(403, wrong.statusCode(), wrong.body());
        assertEquals("Authentication Test", jdbc.queryForObject(
                "SELECT display_name FROM users WHERE email = ?", String.class, email));
    }

    @Test
    void loginUsesHttpOnlyJwtCookieAndLogoutRevokesTheToken() throws Exception {
        String email = newEmail("logout");
        BrowserSession browser = newBrowser();
        String csrf = fetchCsrf(browser);
        assertEquals(201, postJson(
                browser,
                "/api/v1/auth/register",
                csrf,
                registrationBody(email, PASSWORD),
                null).statusCode());

        csrf = fetchCsrf(browser);
        HttpResponse<String> login = postJson(
                browser,
                "/api/v1/auth/login",
                csrf,
                loginBody(email, PASSWORD),
                null);
        assertEquals(200, login.statusCode(), login.body());
        assertFalse(login.body().contains("password_hash"));
        assertFalse(login.body().contains("access_token"));

        String setCookie = login.headers().allValues("set-cookie").stream()
                .filter(value -> value.startsWith("LF_ACCESS="))
                .findFirst()
                .orElseThrow();
        assertTrue(setCookie.contains("HttpOnly"));
        assertTrue(setCookie.contains("SameSite=Strict"));
        assertTrue(setCookie.contains("Path=/api/v1"));
        String jwt = setCookie.substring("LF_ACCESS=".length(), setCookie.indexOf(';'));
        assertFalse(jwt.isBlank());

        String[] jwtParts = jwt.split("\\.");
        jwtParts[2] = (jwtParts[2].startsWith("A") ? "B" : "A") + jwtParts[2].substring(1);
        HttpResponse<String> tamperedToken = getWithBearer(
                newBrowser(),
                "/api/v1/users/me",
                String.join(".", jwtParts));
        assertEquals(401, tamperedToken.statusCode());

        HttpResponse<String> profile = get(browser, "/api/v1/users/me");
        assertEquals(200, profile.statusCode(), profile.body());
        assertTrue(profile.body().contains(email));
        assertTrue(profile.body().contains("USER"));

        csrf = fetchCsrf(browser);
        HttpResponse<String> logout = postJson(
                browser,
                "/api/v1/auth/logout",
                csrf,
                "{}",
                null);
        assertEquals(204, logout.statusCode());
        assertTrue(logout.headers().allValues("set-cookie").stream()
                .anyMatch(value -> value.startsWith("LF_ACCESS=") && value.contains("Max-Age=0")));

        HttpResponse<String> revokedRequest = getWithBearer(browser, "/api/v1/users/me", jwt);
        assertEquals(401, revokedRequest.statusCode());
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM revoked_tokens
                WHERE user_id = (SELECT user_id FROM users WHERE email = ?)
                """,
                Integer.class,
                email));
    }

    @Test
    void invalidCredentialsAreGenericAndProtectedRoutesRequireAuthentication() throws Exception {
        BrowserSession browser = newBrowser();
        String csrf = fetchCsrf(browser);
        String registeredEmail = newEmail("wrong-password");
        assertEquals(201, postJson(
                browser,
                "/api/v1/auth/register",
                csrf,
                registrationBody(registeredEmail, PASSWORD),
                null).statusCode());
        csrf = fetchCsrf(browser);
        HttpResponse<String> wrongPassword = postJson(
                browser,
                "/api/v1/auth/login",
                csrf,
                loginBody(registeredEmail, "Another Incorrect Password 7!"),
                null);
        assertEquals(401, wrongPassword.statusCode());
        assertTrue(wrongPassword.body().contains("Email or password is incorrect."));

        BrowserSession unknownUserBrowser = newBrowser();
        csrf = fetchCsrf(unknownUserBrowser);
        HttpResponse<String> invalidLogin = postJson(
                unknownUserBrowser,
                "/api/v1/auth/login",
                csrf,
                loginBody(newEmail("missing"), PASSWORD),
                null);
        assertEquals(401, invalidLogin.statusCode());
        assertTrue(invalidLogin.body().contains("Email or password is incorrect."));

        assertEquals(401, get(unknownUserBrowser, "/api/v1/users/me").statusCode());
        assertEquals(401, get(unknownUserBrowser, "/api/v1/admin/me").statusCode());
    }

    @Test
    void regularUserCannotAccessAdminRoutesAndBootstrapIsOneTime() throws Exception {
        String regularEmail = newEmail("regular");
        BrowserSession regular = newBrowser();
        String csrf = fetchCsrf(regular);
        assertEquals(201, postJson(
                regular,
                "/api/v1/auth/register",
                csrf,
                registrationBody(regularEmail, PASSWORD),
                null).statusCode());
        csrf = fetchCsrf(regular);
        assertEquals(200, postJson(
                regular,
                "/api/v1/auth/login",
                csrf,
                loginBody(regularEmail, PASSWORD),
                null).statusCode());
        assertEquals(403, get(regular, "/api/v1/admin/me").statusCode());

        String administratorEmail = newEmail("first-admin");
        BrowserSession bootstrapBrowser = newBrowser();
        csrf = fetchCsrf(bootstrapBrowser);

        HttpResponse<String> wrongSecret = postJson(
                bootstrapBrowser,
                "/api/v1/admin/bootstrap",
                csrf,
                registrationBody(administratorEmail, PASSWORD),
                "X-Admin-Bootstrap-Secret",
                "not-the-bootstrap-secret");
        assertEquals(401, wrongSecret.statusCode());

        HttpResponse<String> provisioned = postJson(
                bootstrapBrowser,
                "/api/v1/admin/bootstrap",
                csrf,
                registrationBody(administratorEmail, PASSWORD),
                "X-Admin-Bootstrap-Secret",
                bootstrapSecret);
        assertEquals(201, provisioned.statusCode(), provisioned.body());
        assertTrue(provisioned.body().contains("ADMIN"));
        assertFalse(provisioned.body().contains(PASSWORD));

        HttpResponse<String> secondBootstrap = postJson(
                bootstrapBrowser,
                "/api/v1/admin/bootstrap",
                csrf,
                registrationBody(newEmail("second-admin"), PASSWORD),
                "X-Admin-Bootstrap-Secret",
                bootstrapSecret);
        assertEquals(409, secondBootstrap.statusCode());
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM user_roles ur
                JOIN roles r ON r.role_id = ur.role_id
                JOIN users u ON u.user_id = ur.user_id
                WHERE r.role_code = 'ADMIN' AND u.email LIKE ?
                """,
                Integer.class,
                emailPrefix + "%"));

        csrf = fetchCsrf(bootstrapBrowser);
        HttpResponse<String> adminLogin = postJson(
                bootstrapBrowser,
                "/api/v1/auth/login",
                csrf,
                loginBody(administratorEmail, PASSWORD),
                null);
        assertEquals(200, adminLogin.statusCode(), adminLogin.body());
        assertEquals(200, get(bootstrapBrowser, "/api/v1/admin/me").statusCode());
    }

    @Test
    void concurrentBootstrapRequestsCreateOnlyOneAdministrator() throws Exception {
        String firstAdminEmail = newEmail("parallel-admin-a");
        String secondAdminEmail = newEmail("parallel-admin-b");
        BrowserSession firstBrowser = newBrowser();
        BrowserSession secondBrowser = newBrowser();
        String firstCsrf = fetchCsrf(firstBrowser);
        String secondCsrf = fetchCsrf(secondBrowser);
        CountDownLatch startTogether = new CountDownLatch(1);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> first = workers.submit(() -> {
                if (!startTogether.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Bootstrap concurrency test did not start.");
                }
                return postJson(
                        firstBrowser,
                        "/api/v1/admin/bootstrap",
                        firstCsrf,
                        registrationBody(firstAdminEmail, PASSWORD),
                        "X-Admin-Bootstrap-Secret",
                        bootstrapSecret).statusCode();
            });
            Future<Integer> second = workers.submit(() -> {
                if (!startTogether.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Bootstrap concurrency test did not start.");
                }
                return postJson(
                        secondBrowser,
                        "/api/v1/admin/bootstrap",
                        secondCsrf,
                        registrationBody(secondAdminEmail, PASSWORD),
                        "X-Admin-Bootstrap-Secret",
                        bootstrapSecret).statusCode();
            });
            startTogether.countDown();

            List<Integer> statuses = List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
            assertEquals(1, statuses.stream().filter(status -> status == 201).count());
            assertEquals(1, statuses.stream().filter(status -> status == 409).count());
            assertEquals(1, jdbc.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM user_roles ur
                    JOIN roles r ON r.role_id = ur.role_id
                    JOIN users u ON u.user_id = ur.user_id
                    WHERE r.role_code = 'ADMIN' AND u.email LIKE ?
                    """,
                    Integer.class,
                    emailPrefix + "%"));
        } finally {
            workers.shutdownNow();
        }
    }

    @Test
    void expiredJwtIsRejectedByTheDecoder() {
        Instant now = Instant.now();
        JwtClaimsSet expiredClaims = JwtClaimsSet.builder()
                .issuer("https://lost-found.local")
                .subject("123")
                .id(UUID.randomUUID().toString())
                .issuedAt(now.minusSeconds(120))
                .expiresAt(now.minusSeconds(60))
                .claim("roles", List.of("USER"))
                .build();
        String expired = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                expiredClaims)).getTokenValue();

        assertThrows(JwtException.class, () -> jwtDecoder.decode(expired));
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

    private HttpResponse<String> postJson(
            BrowserSession browser,
            String path,
            String csrf,
            String body,
            String extraHeader,
            String extraValue) throws Exception {
        return send(browser, "POST", path, csrf, body, extraHeader == null ? null : new String[]{extraHeader, extraValue});
    }

    private HttpResponse<String> postJson(
            BrowserSession browser,
            String path,
            String csrf,
            String body,
            String extraHeader) throws Exception {
        return postJson(browser, path, csrf, body, extraHeader, extraHeader == null ? null : "");
    }

    private HttpResponse<String> get(BrowserSession browser, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .header("Accept", "application/json")
                .GET()
                .build();
        return browser.client().send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> getWithBearer(BrowserSession browser, String path, String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + token)
                .GET()
                .build();
        return browser.client().send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> send(
            BrowserSession browser,
            String method,
            String path,
            String csrf,
            String body,
            String[] extraHeader) throws Exception {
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
        if (extraHeader != null) {
            request.header(extraHeader[0], extraHeader[1]);
        }
        return browser.client().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }

    private String newEmail(String label) {
        String email = emailPrefix + "-" + label + "@example.test";
        testEmails.add(email);
        return email;
    }

    private String registrationBody(String email, String password) throws Exception {
        return objectMapper.writeValueAsString(new RegisterRequest(email, "Authentication Test", password));
    }

    private String loginBody(String email, String password) throws Exception {
        return objectMapper.writeValueAsString(new LoginRequest(email, password));
    }

    private record BrowserSession(HttpClient client, CookieManager cookies) {
    }
}
