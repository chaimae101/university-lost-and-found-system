package edu.university.lostfound.reports;

import java.time.LocalDateTime;

import edu.university.lostfound.auth.AuthApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ReportController {

    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    @PostMapping("/reports/lost")
    public ResponseEntity<OwnedReportResponse> createLost(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody LostReportRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reports.createLost(userId(jwt), request));
    }

    @PostMapping("/reports/found")
    public ResponseEntity<OwnedReportResponse> createFound(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody FoundReportRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reports.createFound(userId(jwt), request));
    }

    @GetMapping("/items")
    public ReportPage<PublicItemResponse> search(
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long locationId,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size,
            @RequestParam(defaultValue = "createdAt") String sort,
            @RequestParam(defaultValue = "DESC") String direction) {
        return reports.search(kind, keyword, categoryId, locationId, location, from, to,
                page, size, sort, direction);
    }

    @GetMapping("/items/{reportId}")
    public PublicItemResponse publicDetails(@PathVariable long reportId) {
        return reports.getPublic(reportId);
    }

    @GetMapping("/reports/mine")
    public ReportPage<OwnedReportResponse> myReports(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return reports.listOwned(userId(jwt), kind, status, page, size);
    }

    @GetMapping("/reports/{reportId}")
    public OwnedReportResponse ownDetails(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long reportId) {
        return reports.getOwned(reportId, userId(jwt));
    }

    @PutMapping("/reports/{reportId}")
    public OwnedReportResponse update(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long reportId,
            @Valid @RequestBody UpdateReportRequest request) {
        return reports.updateOwned(reportId, userId(jwt), request);
    }

    @DeleteMapping("/reports/{reportId}")
    public ResponseEntity<Void> withdraw(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long reportId) {
        reports.withdrawOwned(reportId, userId(jwt));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/admin/reports")
    public ReportPage<PublicItemResponse> moderationQueue(
            @RequestParam(required = false) String kind,
            @RequestParam(defaultValue = "SUBMITTED") String status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return reports.listForModeration(kind, status, page, size);
    }

    @GetMapping("/admin/reports/{reportId}")
    public OwnedReportResponse moderationDetails(@PathVariable long reportId) {
        return reports.getForModeration(reportId);
    }

    @PostMapping("/reports/{reportId}/recovery")
    public OwnedReportResponse markRecovered(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long reportId,
            @Valid @RequestBody RecoveryRequest request) {
        return reports.markLostItemRecovered(reportId, userId(jwt), request);
    }

    @PatchMapping("/admin/reports/{reportId}/moderation")
    public ResponseEntity<Void> moderate(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long reportId,
            @Valid @RequestBody ModerationRequest request) {
        reports.moderate(reportId, userId(jwt), request);
        return ResponseEntity.noContent().build();
    }

    private long userId(Jwt jwt) {
        try {
            return Long.parseLong(jwt.getSubject());
        } catch (RuntimeException exception) {
            throw new AuthApiException(
                    HttpStatus.UNAUTHORIZED,
                    "INVALID_TOKEN",
                    "Authentication is required.");
        }
    }
}
