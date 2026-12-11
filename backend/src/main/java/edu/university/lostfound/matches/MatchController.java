package edu.university.lostfound.matches;

import edu.university.lostfound.auth.AuthApiException;
import edu.university.lostfound.reports.ReportPage;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/matches")
public class MatchController {

    private final MatchingService matching;

    public MatchController(MatchingService matching) {
        this.matching = matching;
    }

    @GetMapping
    public ReportPage<UserMatchResponse> listMine(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String strength,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return matching.listForUser(userId(jwt), strength, page, size);
    }

    @GetMapping("/{suggestionId}")
    public UserMatchResponse getMine(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long suggestionId) {
        return matching.getForUser(suggestionId, userId(jwt));
    }

    @PostMapping("/{suggestionId}/dismiss")
    public MatchDismissResponse dismiss(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long suggestionId) {
        return matching.dismissForUser(suggestionId, userId(jwt));
    }

    private long userId(Jwt jwt) {
        try {
            return Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException exception) {
            throw new AuthApiException(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "Authentication is required.");
        }
    }
}
