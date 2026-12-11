package edu.university.lostfound.matches;

import edu.university.lostfound.auth.AuthApiException;
import edu.university.lostfound.reports.ReportPage;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/matches")
public class AdminMatchController {

    private final MatchingService matching;

    public AdminMatchController(MatchingService matching) {
        this.matching = matching;
    }

    @GetMapping
    public ReportPage<AdminMatchSummaryResponse> list(
            @RequestParam(required = false) String reviewStatus,
            @RequestParam(required = false) String strength,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return matching.listForAdmin(reviewStatus, strength, page, size);
    }

    @GetMapping("/{suggestionId}")
    public AdminMatchDetailsResponse get(@PathVariable long suggestionId) {
        return matching.getForAdmin(suggestionId);
    }

    @PatchMapping("/{suggestionId}/review")
    public AdminMatchDetailsResponse review(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long suggestionId,
            @Valid @RequestBody MatchReviewRequest request) {
        return matching.review(suggestionId, userId(jwt), request);
    }

    private long userId(Jwt jwt) {
        try {
            return Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException exception) {
            throw new AuthApiException(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "Authentication is required.");
        }
    }
}
