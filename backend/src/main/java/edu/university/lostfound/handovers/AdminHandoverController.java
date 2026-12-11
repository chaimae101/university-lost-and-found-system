package edu.university.lostfound.handovers;

import java.net.URI;

import edu.university.lostfound.auth.AuthApiException;
import edu.university.lostfound.reports.ReportPage;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/handovers")
public class AdminHandoverController {

    private final HandoverService handovers;

    public AdminHandoverController(HandoverService handovers) {
        this.handovers = handovers;
    }

    @PostMapping
    public ResponseEntity<HandoverDetailsResponse> create(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateHandoverRequest request) {
        HandoverDetailsResponse created = handovers.create(userId(jwt), request);
        return ResponseEntity.created(URI.create("/api/v1/admin/handovers/" + created.handoverId()))
                .body(created);
    }

    @GetMapping
    public ReportPage<AdminHandoverSummaryResponse> list(
            @RequestParam(required = false) String outcome,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return handovers.listForAdmin(outcome, page, size);
    }

    @GetMapping("/{handoverId}")
    public HandoverDetailsResponse get(@PathVariable long handoverId) {
        return handovers.getForAdmin(handoverId);
    }

    @PatchMapping("/{handoverId}/cancel")
    public HandoverDetailsResponse cancel(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long handoverId,
            @Valid @RequestBody CancelHandoverRequest request) {
        return handovers.cancel(handoverId, userId(jwt), request);
    }

    @PatchMapping("/{handoverId}/complete")
    public HandoverDetailsResponse complete(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long handoverId,
            @Valid @RequestBody CompleteHandoverRequest request) {
        return handovers.complete(handoverId, userId(jwt), request);
    }

    private long userId(Jwt jwt) {
        try {
            return Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException exception) {
            throw new AuthApiException(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "Authentication is required.");
        }
    }
}
