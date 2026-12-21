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

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SpaServingIntegrationTest {

    @LocalServerPort
    private int port;

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Accept", "text/html,application/json")
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void servesThePackagedSpaShellForClientRoutesWithoutAuthentication() throws Exception {
        for (String path : new String[] {
                "/", "/login", "/register", "/items/42", "/reports/new", "/reports/42/edit",
                "/me", "/me/reports", "/me/matches", "/admin", "/admin/claims"
        }) {
            HttpResponse<String> response = get(path);
            assertEquals(200, response.statusCode(), path + " -> " + response.body());
            assertTrue(response.body().contains("Found Desk test shell"), path + " did not serve index.html");
        }
    }

    @Test
    void exposesAnUnauthenticatedHealthEndpoint() throws Exception {
        HttpResponse<String> response = get("/healthz");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("\"status\":\"UP\""), response.body());
    }

    @Test
    void apiRoutesKeepTheirExistingSecurityInsteadOfFallingBackToTheSpa() throws Exception {
        HttpResponse<String> me = get("/api/v1/users/me");
        assertEquals(401, me.statusCode(), me.body());
        assertFalse(me.body().contains("Found Desk test shell"));

        HttpResponse<String> unknown = get("/api/v1/not-a-real-endpoint");
        assertEquals(401, unknown.statusCode(), unknown.body());
        assertFalse(unknown.body().contains("Found Desk test shell"));

        HttpResponse<String> publicItems = get("/api/v1/items");
        assertEquals(200, publicItems.statusCode(), publicItems.body());
        assertFalse(publicItems.body().contains("Found Desk test shell"));
    }
}
