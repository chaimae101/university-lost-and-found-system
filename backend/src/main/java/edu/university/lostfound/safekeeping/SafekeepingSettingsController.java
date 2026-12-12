package edu.university.lostfound.safekeeping;

import edu.university.lostfound.auth.AuthApiException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/safekeeping/settings")
public class SafekeepingSettingsController {

    private final SafekeepingSettingsService settings;

    public SafekeepingSettingsController(SafekeepingSettingsService settings) {
        this.settings = settings;
    }

    @GetMapping
    public SafekeepingSettingsResponse get() {
        return settings.get();
    }

    @PutMapping
    public SafekeepingSettingsResponse update(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SafekeepingSettingsRequest request) {
        return settings.update(userId(jwt), request);
    }

    private long userId(Jwt jwt) {
        try {
            return Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException exception) {
            throw new AuthApiException(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN",
                    "Authentication is required.");
        }
    }
}
