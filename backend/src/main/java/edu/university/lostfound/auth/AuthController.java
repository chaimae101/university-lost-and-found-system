package edu.university.lostfound.auth;

import java.time.Duration;
import java.time.Instant;

import edu.university.lostfound.security.AuthCookieFactory;
import edu.university.lostfound.security.JwtTokenService;
import edu.university.lostfound.security.JwtTokenService.IssuedToken;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class AuthController {

    private final UserAccountService userAccounts;
    private final JwtTokenService tokens;
    private final TokenRevocationRepository revocations;
    private final AuthCookieFactory cookies;

    public AuthController(
            UserAccountService userAccounts,
            JwtTokenService tokens,
            TokenRevocationRepository revocations,
            AuthCookieFactory cookies) {
        this.userAccounts = userAccounts;
        this.tokens = tokens;
        this.revocations = revocations;
        this.cookies = cookies;
    }

    @GetMapping("/auth/csrf")
    public ResponseEntity<Void> csrf(CsrfToken csrfToken) {
        csrfToken.getToken();
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/auth/register")
    public ResponseEntity<AuthUserResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(201).body(userAccounts.register(request));
    }

    @PostMapping("/auth/login")
    public ResponseEntity<AuthUserResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthUser user = userAccounts.authenticate(request);
        IssuedToken token = tokens.issue(user);
        Duration maxAge = Duration.between(Instant.now(), token.expiresAt());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookies.issue(token.value(), maxAge))
                .body(AuthUserResponse.from(user));
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal Jwt jwt) {
        long userId;
        try {
            userId = Long.parseLong(jwt.getSubject());
        } catch (RuntimeException exception) {
            throw new AuthApiException(
                    org.springframework.http.HttpStatus.UNAUTHORIZED,
                    "INVALID_TOKEN",
                    "Authentication is required.");
        }
        if (jwt.getId() == null || jwt.getExpiresAt() == null) {
            throw new AuthApiException(
                    org.springframework.http.HttpStatus.UNAUTHORIZED,
                    "INVALID_TOKEN",
                    "Authentication is required.");
        }
        revocations.revoke(jwt.getId(), userId, jwt.getExpiresAt());
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookies.clear())
                .build();
    }
}
