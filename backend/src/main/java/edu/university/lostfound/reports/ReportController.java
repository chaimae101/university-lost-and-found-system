package edu.university.lostfound.reports;

import java.time.LocalDateTime;

import edu.university.lostfound.auth.AuthApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.util.List;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class ReportController {

    private final ReportService reports;
    private final ReportImageService reportImages;

    public ReportController(ReportService reports, ReportImageService reportImages) {
        this.reports = reports;
        this.reportImages = reportImages;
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

    @GetMapping("/items/{reportId}/images/{imageId}")
    public ResponseEntity<Resource> publicImage(
            @PathVariable long reportId,
            @PathVariable long imageId,
            @AuthenticationPrincipal Jwt jwt) {
        return imageResponse(
                reportImages.download(reportId, imageId, jwt == null ? null : userIdOrNull(jwt), isStaff(jwt)),
                imageId);
    }

    @GetMapping("/reports/{reportId}/images/{imageId}")
    public ResponseEntity<Resource> ownImage(
            @PathVariable long reportId,
            @PathVariable long imageId,
            @AuthenticationPrincipal Jwt jwt) {
        return imageResponse(
                reportImages.download(reportId, imageId, userId(jwt), isStaff(jwt)),
                imageId);
    }

    @PostMapping("/reports/{reportId}/images")
    public ResponseEntity<ReportImageResponse> uploadImage(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long reportId,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String altText) {
        ReportImageResponse uploaded = reportImages.upload(reportId, userId(jwt), file, altText);
        return ResponseEntity.created(URI.create(
                        "/api/v1/reports/" + reportId + "/images/" + uploaded.imageId()))
                .body(uploaded);
    }

    @PutMapping("/reports/{reportId}/images/{imageId}")
    public ReportImageResponse replaceImage(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long reportId,
            @PathVariable long imageId,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String altText) {
        return reportImages.replace(reportId, imageId, userId(jwt), file, altText);
    }

    @DeleteMapping("/reports/{reportId}/images/{imageId}")
    public ResponseEntity<Void> deleteImage(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long reportId,
            @PathVariable long imageId) {
        reportImages.delete(reportId, imageId, userId(jwt));
        return ResponseEntity.noContent().build();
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

    private ResponseEntity<Resource> imageResponse(ReportImageService.ImageDownload image, long imageId) {
        try {
            long size = Files.size(image.resource().getFile().toPath());
            CacheControl cache = image.publicCacheable()
                    ? CacheControl.maxAge(java.time.Duration.ofHours(1)).cachePublic()
                    : CacheControl.noStore().cachePrivate();
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(image.mediaType()))
                    .contentLength(size)
                    .cacheControl(cache)
                    .header("X-Content-Type-Options", "nosniff")
                    .header(
                            HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.inline().filename("report-image-" + imageId).build().toString())
                    .body(image.resource());
        } catch (IOException exception) {
            throw new AuthApiException(HttpStatus.INTERNAL_SERVER_ERROR, "IMAGE_READ_FAILED",
                    "The report image could not be read.");
        }
    }

    private boolean isStaff(Jwt jwt) {
        if (jwt == null) {
            return false;
        }
        List<String> roles = jwt.getClaimAsStringList("roles");
        return roles != null && (roles.contains("ADMIN") || roles.contains("STAFF"));
    }

    private Long userIdOrNull(Jwt jwt) {
        try {
            return Long.parseLong(jwt.getSubject());
        } catch (RuntimeException exception) {
            return null;
        }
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
