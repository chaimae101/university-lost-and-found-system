package edu.university.lostfound.web;

import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Serves the single-page application shell for client-side routes when the
 * Vite build is packaged with the API (single-origin production image).
 *
 * <p>Only GET requests for the SPA's own route prefixes are forwarded. Every
 * API route stays under {@code /api/**}, so no unknown API path can reach the
 * SPA shell by accident.
 */
@Hidden
@Controller
public class SpaForwardController {

    @GetMapping({
        "/",
        "/login",
        "/register",
        "/items/{id}",
        "/reports/new",
        "/reports/{id}/edit",
        "/me",
        "/me/{section}",
        "/admin",
        "/admin/{section}"
    })
    public String index() {
        return "forward:/index.html";
    }
}
