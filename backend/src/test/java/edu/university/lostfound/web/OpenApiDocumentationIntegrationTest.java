package edu.university.lostfound.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
class OpenApiDocumentationIntegrationTest {

    @LocalServerPort
    private int port;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Accept", "*/*")
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void generatedOpenApiDocumentDescribesTheRealApiRoutes() throws Exception {
        HttpResponse<String> response = get("/v3/api-docs");
        assertEquals(200, response.statusCode(), response.body());

        JsonNode document = objectMapper.readTree(response.body());
        assertTrue(document.path("openapi").asText().startsWith("3."), document.path("openapi").asText());
        assertTrue(document.path("info").path("title").asText().contains("The Found Desk"));
        assertTrue(document.path("info").path("version").asText().equals("1.0"));

        JsonNode paths = document.path("paths");
        assertTrue(paths.size() >= 50, "Expected the generated document to cover the API, found " + paths.size() + " paths.");
        for (String expected : new String[] {
                "/api/v1/auth/login",
                "/api/v1/auth/csrf",
                "/api/v1/items",
                "/api/v1/reports/lost",
                "/api/v1/reports/{reportId}/images/{imageId}",
                "/api/v1/claims",
                "/api/v1/matches",
                "/api/v1/admin/matches/{suggestionId}/review",
                "/api/v1/admin/matching/settings",
                "/api/v1/admin/safekeeping/settings",
                "/api/v1/admin/analytics/overview",
                "/api/v1/admin/accounts"
        }) {
            assertTrue(paths.has(expected), "OpenAPI document is missing path " + expected);
        }
        // Infrastructure routes are hidden from the API document.
        assertFalse(paths.has("/healthz"));
        assertFalse(paths.has("/swagger-ui/index.html"));
    }

    @Test
    void interactiveSwaggerUiIsServedWithoutBreakingApiSecurity() throws Exception {
        HttpResponse<String> ui = get("/swagger-ui/index.html");
        assertEquals(200, ui.statusCode());
        assertTrue(ui.body().toLowerCase().contains("swagger-ui"), "Swagger UI page was not served.");

        HttpResponse<String> redirect = get("/swagger-ui.html");
        assertEquals(200, redirect.statusCode(), "Expected /swagger-ui.html to redirect to the UI.");

        // Swagger UI's request interceptor mirrors the XSRF-TOKEN cookie into the
        // X-XSRF-TOKEN header, so "Try it out" works for authenticated calls.
        HttpResponse<String> initializer = get("/swagger-ui/swagger-initializer.js");
        assertEquals(200, initializer.statusCode());
        assertTrue(
                initializer.body().contains("XSRF-TOKEN") && initializer.body().contains("X-XSRF-TOKEN"),
                "Swagger UI should include the CSRF cookie-to-header interceptor.");

        HttpResponse<String> secured = get("/api/v1/users/me");
        assertEquals(401, secured.statusCode(), "Adding API docs must not weaken API authentication.");
    }
}
