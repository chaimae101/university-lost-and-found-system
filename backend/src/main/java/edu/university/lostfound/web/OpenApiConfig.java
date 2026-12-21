package edu.university.lostfound.web;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI metadata for the generated API documentation and Swagger UI.
 *
 * <p>The JSON document is served at {@code /v3/api-docs} and the interactive UI
 * at {@code /swagger-ui/index.html}. Both are generated from the real
 * controller mappings and request/response types.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI foundDeskOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("The Found Desk - University Lost & Found API")
                        .version("1.0")
                        .description("""
                                REST API for The Found Desk: public browse, reports and photos, \
                                rules-v3 matching (seven weighted factors with photo similarity), \
                                private claims and evidence, safekeeping and custody, handovers, \
                                in-app and STOMP WebSocket notifications, analytics, audit and \
                                administration.

                                Browser clients sign in with the HttpOnly LF_ACCESS cookie and send \
                                X-XSRF-TOKEN (matching the XSRF-TOKEN cookie) on every state-changing \
                                request. Non-browser clients may send Authorization: Bearer <JWT> \
                                instead; those requests are exempt from CSRF. A live reference with \
                                request and response examples is in docs/api/API_REFERENCE.md."""))
                .components(new Components().addSecuritySchemes(
                        "bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
