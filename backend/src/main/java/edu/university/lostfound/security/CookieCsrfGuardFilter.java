package edu.university.lostfound.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Enforces double-submit-cookie CSRF protection for browser requests.
 *
 * <p>Spring Security's OAuth2 resource-server configurer ignores CSRF for any
 * request its bearer-token resolver can authenticate. Because this application
 * also reads the JWT from an HttpOnly cookie, that default would exempt every
 * signed-in browser request. This filter runs before Spring's {@code CsrfFilter}
 * and requires unsafe requests without an explicit {@code Authorization} header
 * to carry an {@code X-XSRF-TOKEN} header matching the {@code XSRF-TOKEN}
 * cookie. An attacker site can neither read the cookie nor attach the header,
 * and browsers never send an Authorization header automatically.
 */
final class CookieCsrfGuardFilter extends OncePerRequestFilter {

    static final String COOKIE_NAME = "XSRF-TOKEN";
    static final String HEADER_NAME = "X-XSRF-TOKEN";
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "TRACE", "OPTIONS");

    private final AccessDeniedHandler accessDeniedHandler;

    CookieCsrfGuardFilter(AccessDeniedHandler accessDeniedHandler) {
        this.accessDeniedHandler = accessDeniedHandler;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (SAFE_METHODS.contains(request.getMethod())) {
            return true;
        }
        // Requests authenticated by an explicit Authorization header come from
        // non-browser API clients, which browsers cannot forge cross-site.
        return StringUtils.hasText(request.getHeader("Authorization"));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String cookieToken = cookieValue(request);
        String headerToken = request.getHeader(HEADER_NAME);
        if (cookieToken == null
                || !StringUtils.hasText(headerToken)
                || !MessageDigest.isEqual(
                        cookieToken.getBytes(StandardCharsets.UTF_8),
                        headerToken.getBytes(StandardCharsets.UTF_8))) {
            accessDeniedHandler.handle(request, response, new AccessDeniedException("Invalid CSRF token."));
            return;
        }
        filterChain.doFilter(request, response);
    }

    private String cookieValue(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (COOKIE_NAME.equals(cookie.getName()) && StringUtils.hasText(cookie.getValue())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
