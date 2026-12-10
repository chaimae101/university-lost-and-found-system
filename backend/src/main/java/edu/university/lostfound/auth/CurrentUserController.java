package edu.university.lostfound.auth;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CurrentUserController {

    private final UserAccountService userAccounts;

    public CurrentUserController(UserAccountService userAccounts) {
        this.userAccounts = userAccounts;
    }

    @GetMapping("/users/me")
    public AuthUserResponse currentUser(@AuthenticationPrincipal Jwt jwt) {
        return findCurrent(jwt);
    }

    @PutMapping("/users/me")
    public AuthUserResponse updateCurrentUser(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdateProfileRequest request) {
        return userAccounts.updateProfile(userId(jwt), request);
    }

    @GetMapping("/admin/me")
    public AuthUserResponse currentAdministrator(@AuthenticationPrincipal Jwt jwt) {
        return findCurrent(jwt);
    }

    private AuthUserResponse findCurrent(Jwt jwt) {
        try {
            return AuthUserResponse.from(userAccounts.getActiveUser(Long.parseLong(jwt.getSubject())));
        } catch (NumberFormatException exception) {
            throw new AuthApiException(
                    org.springframework.http.HttpStatus.UNAUTHORIZED,
                    "INVALID_TOKEN",
                    "Authentication is required.");
        }
    }

    private long userId(Jwt jwt) {
        try {
            return Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException exception) {
            throw new AuthApiException(
                    org.springframework.http.HttpStatus.UNAUTHORIZED,
                    "INVALID_TOKEN",
                    "Authentication is required.");
        }
    }
}
