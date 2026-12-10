package edu.university.lostfound.security;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
public class AuthCookieFactory {

    private final String cookieName;
    private final boolean secure;
    private final String sameSite;

    public AuthCookieFactory(
            @Value("${app.security.access-cookie-name}") String cookieName,
            @Value("${app.security.cookie-secure}") boolean secure,
            @Value("${app.security.cookie-same-site}") String sameSite) {
        this.cookieName = cookieName;
        this.secure = secure;
        this.sameSite = sameSite;
    }

    public String issue(String token, Duration maxAge) {
        return ResponseCookie.from(cookieName, token)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path("/api/v1")
                .maxAge(maxAge)
                .build()
                .toString();
    }

    public String clear() {
        return ResponseCookie.from(cookieName, "")
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path("/api/v1")
                .maxAge(Duration.ZERO)
                .build()
                .toString();
    }

    public String name() {
        return cookieName;
    }
}
