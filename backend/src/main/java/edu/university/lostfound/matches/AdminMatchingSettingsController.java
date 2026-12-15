package edu.university.lostfound.matches;

import edu.university.lostfound.auth.AuthApiException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/matching/settings")
public class AdminMatchingSettingsController {

    private final MatchingService matching;

    public AdminMatchingSettingsController(MatchingService matching) {
        this.matching = matching;
    }

    @GetMapping
    public MatchingSettingsResponse get() {
        return matching.getSettings();
    }

    @PutMapping
    public MatchingSettingsResponse update(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody MatchingSettingsRequest request) {
        return matching.updateSettings(userId(jwt), request);
    }

    @PostMapping("/reconcile")
    public MatchReconcileResponse reconcile() {
        int reportsRecomputed = matching.reconcileAll();
        return new MatchReconcileResponse(
                reportsRecomputed,
                matching.getSettings().algorithmVersion());
    }

    private long userId(Jwt jwt) {
        try {
            return Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException exception) {
            throw new AuthApiException(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "Authentication is required.");
        }
    }
}
