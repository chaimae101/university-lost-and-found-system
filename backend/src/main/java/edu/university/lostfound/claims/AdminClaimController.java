package edu.university.lostfound.claims;

import edu.university.lostfound.auth.AuthApiException;
import edu.university.lostfound.reports.ReportPage;
import jakarta.validation.Valid;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

@RestController
@RequestMapping("/api/v1/admin/claims")
public class AdminClaimController {

    private final ClaimService claims;

    public AdminClaimController(ClaimService claims) {
        this.claims = claims;
    }

    @GetMapping
    public ReportPage<AdminClaimSummaryResponse> list(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return claims.listForAdmin(status, page, size);
    }

    @GetMapping("/{claimId}")
    public ClaimDetailsResponse get(@PathVariable long claimId) {
        return claims.getForAdmin(claimId);
    }

    @PatchMapping("/{claimId}/status")
    public ClaimDetailsResponse decide(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long claimId,
            @Valid @RequestBody ClaimDecisionRequest request) {
        return claims.decide(claimId, userId(jwt), request);
    }

    @GetMapping("/{claimId}/evidence/{evidenceId}")
    public ResponseEntity<Resource> downloadEvidence(
            @PathVariable long claimId,
            @PathVariable long evidenceId) {
        ClaimEvidenceDownload evidence = claims.downloadAdminEvidence(claimId, evidenceId);
        try {
            long actualSize = java.nio.file.Files.size(evidence.file());
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(evidence.mediaType()))
                    .contentLength(actualSize)
                    .cacheControl(CacheControl.noStore().cachePrivate())
                    .header("X-Content-Type-Options", "nosniff")
                    .header(
                            HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.attachment()
                                    .filename("claim-evidence-" + evidenceId)
                                    .build()
                                    .toString())
                    .body(new FileSystemResource(evidence.file()));
        } catch (IOException exception) {
            throw new AuthApiException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "EVIDENCE_READ_FAILED",
                    "The evidence file could not be read.");
        }
    }

    private long userId(Jwt jwt) {
        try {
            return Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException exception) {
            throw new AuthApiException(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "Authentication is required.");
        }
    }
}
