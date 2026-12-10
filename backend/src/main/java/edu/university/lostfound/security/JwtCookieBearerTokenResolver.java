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
        String headerToken = authorizationHeaderResolver.resolve(request);
        String cookieToken = findCookieToken(request);
        if (headerToken != null && cookieToken != null && !headerToken.equals(cookieToken)) {
            throw new org.springframework.security.oauth2.server.resource.InvalidBearerTokenException(
                    "Conflicting authentication credentials.");
        }
        return headerToken != null ? headerToken : cookieToken;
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
