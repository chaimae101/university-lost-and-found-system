package edu.university.lostfound.web;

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

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ApiErrorContractIntegrationTest {

    @LocalServerPort
    private int port;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
    private final HttpClient client = HttpClient.newBuilder()
            .cookieHandler(cookies)
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @Test
    void invalidQueryAndPathParametersReturnTheUnifiedErrorEnvelope() throws Exception {
        assertApiError(get("/api/v1/items?categoryId=not-a-number"), 400, "INVALID_PARAMETER");
        assertApiError(get("/api/v1/items/not-a-number"), 400, "INVALID_PARAMETER");
    }

    @Test
    void malformedJsonAndUnsupportedMediaTypeReturnTheUnifiedErrorEnvelope() throws Exception {
        String csrf = fetchCsrf();

        HttpResponse<String> malformed = send(
                "POST",
                "/api/v1/auth/login",
                "application/json",
                "{\"email\":",
                csrf);
        assertApiError(malformed, 400, "INVALID_REQUEST_BODY");

        HttpResponse<String> unsupportedMediaType = send(
                "POST",
                "/api/v1/auth/login",
                "text/plain",
                "email=student@example.test&password=not-json",
                csrf);
        assertApiError(unsupportedMediaType, 415, "UNSUPPORTED_MEDIA_TYPE");
    }

    private void assertApiError(HttpResponse<String> response, int expectedStatus, String expectedCode) throws Exception {
        assertEquals(expectedStatus, response.statusCode(), response.body());
        assertTrue(
                response.headers().firstValue("Content-Type").orElse("").startsWith("application/json"),
                "Expected JSON error content type, got " + response.headers().firstValue("Content-Type"));
        JsonNode body = objectMapper.readTree(response.body());
        assertEquals(expectedStatus, body.path("status").asInt(), response.body());
        assertEquals(expectedCode, body.path("code").asText(), response.body());
        assertFalse(body.path("message").asText().isBlank(), response.body());
        assertFalse(body.path("timestamp").asText().isBlank(), response.body());
        assertFalse(body.has("error"), "Default Spring error fields must not leak into the API contract: " + response.body());
    }

    private String fetchCsrf() throws Exception {
        HttpResponse<String> response = get("/api/v1/auth/csrf");
        assertEquals(204, response.statusCode(), response.body());
        return cookies.getCookieStore().getCookies().stream()
                .filter(cookie -> "XSRF-TOKEN".equals(cookie.getName()))
                .map(HttpCookie::getValue)
                .findFirst()
                .orElseThrow(() -> new AssertionError("CSRF cookie was not set."));
    }

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .header("Accept", "application/json")
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> send(String method, String path, String contentType, String body, String csrf)
            throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .header("Accept", "application/json")
                .header("Content-Type", contentType)
                .header("X-XSRF-TOKEN", csrf)
                .method(method, HttpRequest.BodyPublishers.ofString(body))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }
}
