package edu.university.lostfound.claims;

import java.io.IOException;
import java.net.URI;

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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/claims")
public class ClaimController {

    private final ClaimService claims;

    public ClaimController(ClaimService claims) {
        this.claims = claims;
    }

    @GetMapping("/declaration")
    public ClaimDeclarationTemplateResponse declaration() {
        return claims.currentDeclaration();
    }

    @PostMapping
    public ResponseEntity<ClaimDetailsResponse> submit(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ClaimSubmissionRequest request) {
        ClaimDetailsResponse created = claims.submit(userId(jwt), request);
        return ResponseEntity.created(URI.create("/api/v1/claims/" + created.claimId())).body(created);
    }

    @GetMapping
    public ReportPage<ClaimSummaryResponse> listMine(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return claims.listMine(userId(jwt), status, page, size);
    }

    @GetMapping("/{claimId}")
    public ClaimDetailsResponse getMine(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long claimId) {
        return claims.getMine(claimId, userId(jwt));
    }

    @PostMapping("/{claimId}/cancel")
    public ClaimDetailsResponse cancel(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long claimId) {
        return claims.cancelMine(claimId, userId(jwt));
    }

    @PostMapping("/{claimId}/responses")
    public ClaimDetailsResponse respond(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long claimId,
            @Valid @RequestBody ClaimantResponseRequest request) {
        return claims.respond(claimId, userId(jwt), request);
    }

    @PostMapping(value = "/{claimId}/evidence", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ClaimEvidenceResponse> uploadEvidence(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long claimId,
            @RequestPart("file") MultipartFile file) {
        ClaimEvidenceResponse uploaded = claims.addEvidence(claimId, userId(jwt), file);
        return ResponseEntity.created(URI.create(
                "/api/v1/claims/" + claimId + "/evidence/" + uploaded.evidenceId()))
                .body(uploaded);
    }

    @GetMapping("/{claimId}/evidence/{evidenceId}")
    public ResponseEntity<Resource> downloadEvidence(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long claimId,
            @PathVariable long evidenceId) {
        return evidenceResponse(claims.downloadOwnEvidence(claimId, evidenceId, userId(jwt)), evidenceId);
    }

    private ResponseEntity<Resource> evidenceResponse(ClaimEvidenceDownload evidence, long evidenceId) {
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
