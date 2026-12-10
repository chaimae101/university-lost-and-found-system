package edu.university.lostfound.safekeeping;

import edu.university.lostfound.auth.AuthApiException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

@RestController
@RequestMapping("/api/v1/admin/found-reports/{reportId}/safekeeping")
public class SafekeepingController {

    private final SafekeepingService safekeeping;

    public SafekeepingController(SafekeepingService safekeeping) {
        this.safekeeping = safekeeping;
    }

    @GetMapping
    public SafekeepingDetailsResponse get(@PathVariable long reportId) {
        return safekeeping.get(reportId);
    }

    @PostMapping("/events")
    public SafekeepingDetailsResponse recordEvent(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long reportId,
            @Valid @RequestBody CustodyEventRequest request) {
        return safekeeping.recordCustodyEvent(reportId, userId(jwt), request);
    }

    @PatchMapping("/availability")
    public SafekeepingDetailsResponse updateAvailability(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long reportId,
            @Valid @RequestBody FoundAvailabilityRequest request) {
        return safekeeping.updateAvailability(reportId, userId(jwt), request);
    }

    private long userId(Jwt jwt) {
        try {
            return Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException exception) {
            throw new AuthApiException(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "Authentication is required.");
        }
    }
}
