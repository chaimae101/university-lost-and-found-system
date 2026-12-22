package edu.university.lostfound.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.stereotype.Component;

@Component
public class JwtCookieBearerTokenResolver implements BearerTokenResolver {

    private final AuthCookieFactory cookies;
    private final DefaultBearerTokenResolver authorizationHeaderResolver = new DefaultBearerTokenResolver();

    public JwtCookieBearerTokenResolver(AuthCookieFactory cookies) {
        this.cookies = cookies;
    }

    @Override
    public String resolve(HttpServletRequest request) {
        // Public entry points must work even when the browser still holds an
        // expired, revoked or version-bumped LF_ACCESS cookie; otherwise a stale
        // cookie would block fetching CSRF or signing in again.
        if (isPublicAuthEntryPoint(request)) {
            return null;
        }
        String headerToken = authorizationHeaderResolver.resolve(request);
        String cookieToken = findCookieToken(request);
        if (headerToken != null && cookieToken != null && !headerToken.equals(cookieToken)) {
            throw new org.springframework.security.oauth2.server.resource.InvalidBearerTokenException(
                    "Conflicting authentication credentials.");
        }
        return headerToken != null ? headerToken : cookieToken;
    }

    private boolean isPublicAuthEntryPoint(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        if ("GET".equalsIgnoreCase(method) && "/api/v1/auth/csrf".equals(path)) {
            return true;
        }
        return "POST".equalsIgnoreCase(method)
                && ("/api/v1/auth/login".equals(path)
                        || "/api/v1/auth/register".equals(path)
                        || "/api/v1/admin/bootstrap".equals(path));
    }

    private String findCookieToken(HttpServletRequest request) {
        Cookie[] requestCookies = request.getCookies();
        if (requestCookies == null) {
            return null;
        }
        for (Cookie cookie : requestCookies) {
            if (cookies.name().equals(cookie.getName()) && !cookie.getValue().isBlank()) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
