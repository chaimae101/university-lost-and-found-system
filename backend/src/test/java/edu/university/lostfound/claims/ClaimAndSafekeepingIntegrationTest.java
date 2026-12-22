package edu.university.lostfound.claims;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import edu.university.lostfound.auth.AuthUser;
import edu.university.lostfound.auth.AuthUserResponse;
import edu.university.lostfound.auth.LoginRequest;
import edu.university.lostfound.auth.RegisterRequest;
import edu.university.lostfound.auth.UserRepository;
import edu.university.lostfound.reports.FoundReportRequest;
import edu.university.lostfound.reports.ModerationRequest;
import edu.university.lostfound.reports.OwnedReportResponse;
import edu.university.lostfound.reports.ReportPage;
import edu.university.lostfound.reports.StorageLocationRequest;
import edu.university.lostfound.reports.StorageLocationResponse;
import edu.university.lostfound.security.JwtTokenService;
import edu.university.lostfound.safekeeping.CustodyEventRequest;
import edu.university.lostfound.safekeeping.FoundAvailabilityRequest;
import edu.university.lostfound.safekeeping.SafekeepingDetailsResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ClaimAndSafekeepingIntegrationTest {

    private static final String TEST_PASSWORD = "Claim Workflow Test Password 82!";

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenService jwtTokens;

    @Autowired
    private ClaimEvidenceStorage evidenceStorage;

    private String emailPrefix;
    private final List<String> testEmails = new ArrayList<>();
    private final List<Long> reportIds = new ArrayList<>();
    private final List<Long> storageLocationIds = new ArrayList<>();
    private BrowserSession reporter;
    private BrowserSession claimant;
    private BrowserSession secondClaimant;
    private BrowserSession administrator;
    private long reporterId;
    private long claimantId;
    private long secondClaimantId;
    private long administratorId;
    private long categoryId;
    private long campusLocationId;
    private long storageLocationId;
    private String administratorBearer;

    @BeforeEach
    void createActorsAndStorageFixtures() throws Exception {
        emailPrefix = "workflow-it-" + UUID.randomUUID();
        testEmails.clear();
        reportIds.clear();
        storageLocationIds.clear();

        reporter = registerAndLogin("reporter");
        claimant = registerAndLogin("claimant");
        secondClaimant = registerAndLogin("second-claimant");
        reporterId = userId("reporter");
        claimantId = userId("claimant");
        secondClaimantId = userId("second-claimant");

        String adminEmail = newEmail("admin");
        administratorId = users.create(
                adminEmail,
                passwordEncoder.encode(TEST_PASSWORD),
                "Workflow Test Administrator");
        users.assignRole(administratorId, "USER", null);
        users.assignRole(administratorId, "ADMIN", administratorId);
        AuthUser admin = users.findById(administratorId).orElseThrow();
        administratorBearer = jwtTokens.issue(admin).value();
        administrator = newBrowser();
        fetchCsrf(administrator);

        categoryId = jdbc.queryForObject(
                "SELECT category_id FROM categories WHERE category_code = 'OTHER'",
                Long.class);
        String locationSuffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
        jdbc.update(
                "INSERT INTO campus_locations (location_code, display_name) VALUES (?, ?)",
                "WORKFLOW-" + locationSuffix,
                "Workflow Test Campus");
        campusLocationId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);

        HttpResponse<String> storage = postJson(
                administrator,
                "/api/v1/admin/storage-locations",
                fetchCsrf(administrator),
                new StorageLocationRequest(
                        "WORKFLOW-" + locationSuffix,
                        "Workflow Test Storage",
                        campusLocationId,
                        true),
                administratorBearer);
        assertEquals(201, storage.statusCode(), storage.body());
        StorageLocationResponse storageResponse = objectMapper.readValue(
                storage.body(),
                StorageLocationResponse.class);
        storageLocationId = storageResponse.storageLocationId();
        storageLocationIds.add(storageLocationId);
    }

    @AfterEach
    void cleanWorkflowFixtures() {
        for (Long reportId : reportIds) {
            List<Long> claimIds = jdbc.queryForList(
                    "SELECT claim_id FROM claims WHERE found_report_id = ?",
                    Long.class,
                    reportId);
            for (Long claimId : claimIds) {
                List<String> objectKeys = jdbc.queryForList(
                        "SELECT object_key FROM claim_evidence WHERE claim_id = ?",
                        String.class,
                        claimId);
                objectKeys.forEach(evidenceStorage::delete);
                jdbc.update(
                        "DELETE FROM audit_logs WHERE resource_type = 'CLAIM' AND resource_id = ?",
                        claimId);
                jdbc.update("DELETE FROM notifications WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM handover_records WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM claimant_responses WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM claim_evidence WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM claim_status_history WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM claim_declarations WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM claims WHERE claim_id = ?", claimId);
            }
            jdbc.update(
                    "DELETE FROM audit_logs WHERE resource_type IN ('REPORT', 'SAFEKEEPING') AND resource_id = ?",
                    reportId);
            jdbc.update("DELETE FROM notifications WHERE report_id = ?", reportId);
            jdbc.update("DELETE FROM handover_records WHERE found_report_id = ?", reportId);
            jdbc.update("DELETE FROM custody_events WHERE found_report_id = ?", reportId);
            jdbc.update("DELETE FROM item_state_history WHERE found_report_id = ?", reportId);
            jdbc.update("DELETE FROM report_status_history WHERE report_id = ?", reportId);
            jdbc.update("DELETE FROM found_report_details WHERE report_id = ?", reportId);
            jdbc.update("DELETE FROM item_reports WHERE report_id = ?", reportId);
        }
        for (Long id : storageLocationIds) {
            jdbc.update("DELETE FROM storage_locations WHERE storage_location_id = ?", id);
        }
        jdbc.update("DELETE FROM campus_locations WHERE location_id = ?", campusLocationId);

        for (String email : testEmails) {
            List<Long> ids = jdbc.queryForList("SELECT user_id FROM users WHERE email = ?", Long.class, email);
            for (Long userId : ids) {
                jdbc.update("DELETE FROM audit_logs WHERE actor_id = ?", userId);
                jdbc.update("DELETE FROM revoked_tokens WHERE user_id = ?", userId);
                jdbc.update(
                        "DELETE FROM user_roles WHERE user_id = ? OR assigned_by = ?",
                        userId,
                        userId);
                jdbc.update("DELETE FROM users WHERE user_id = ?", userId);
            }
        }
    }

    @Test
    void claimantCanSubmitTrackRespondAndPrivatelyDownloadEvidence() throws Exception {
        long reportId = createFoundReport("FINDER_HELD", null, true);
        HttpResponse<String> created = submitClaim(claimant, reportId, "The key ring has a distinctive blue mark.");
        assertEquals(201, created.statusCode(), created.body());
        ClaimDetailsResponse claim = objectMapper.readValue(created.body(), ClaimDetailsResponse.class);
        assertEquals("PENDING", claim.status());
        assertEquals(1, claim.statusHistory().size());

        HttpResponse<String> ownClaims = get(claimant, "/api/v1/claims?status=PENDING&page=0&size=10");
        assertEquals(200, ownClaims.statusCode(), ownClaims.body());
        assertTrue(ownClaims.body().contains(Long.toString(claim.claimId())));
        assertEquals(200, get(claimant, "/api/v1/claims/" + claim.claimId()).statusCode());
        assertEquals(404, get(secondClaimant, "/api/v1/claims/" + claim.claimId()).statusCode());
        assertEquals(403, get(claimant, "/api/v1/admin/claims").statusCode());
        HttpResponse<String> reviewQueue = get(administrator, "/api/v1/admin/claims?status=PENDING", administratorBearer);
        assertEquals(200, reviewQueue.statusCode(), reviewQueue.body());
        assertTrue(reviewQueue.body().contains(Long.toString(claim.claimId())));
        HttpResponse<String> adminDetails = get(
                administrator,
                "/api/v1/admin/claims/" + claim.claimId(),
                administratorBearer);
        assertEquals(200, adminDetails.statusCode(), adminDetails.body());
        assertTrue(adminDetails.body().contains("distinctive blue mark"));

        byte[] pdf = "%PDF-1.7\nsynthetic claim evidence\n%%EOF".getBytes(StandardCharsets.US_ASCII);
        HttpResponse<String> upload = postMultipart(
                claimant,
                "/api/v1/claims/" + claim.claimId() + "/evidence",
                fetchCsrf(claimant),
                "evidence.pdf",
                "application/pdf",
                pdf,
                null);
        assertEquals(201, upload.statusCode(), upload.body());
        ClaimEvidenceResponse evidence = objectMapper.readValue(upload.body(), ClaimEvidenceResponse.class);
        assertEquals("application/pdf", evidence.mediaType());
        assertEquals(pdf.length, evidence.sizeBytes());
        assertEquals(400, postMultipart(
                claimant,
                "/api/v1/claims/" + claim.claimId() + "/evidence",
                fetchCsrf(claimant),
                "spoofed.pdf",
                "application/pdf",
                "not actually a document".getBytes(StandardCharsets.UTF_8),
                null).statusCode());

        HttpResponse<byte[]> ownDownload = getBytes(
                claimant,
                "/api/v1/claims/" + claim.claimId() + "/evidence/" + evidence.evidenceId(),
                null);
        assertEquals(200, ownDownload.statusCode());
        assertTrue(ownDownload.headers().firstValue("Cache-Control").orElse("").contains("no-store"));
        assertTrue(java.util.Arrays.equals(pdf, ownDownload.body()));
        assertEquals(404, get(
                secondClaimant,
                "/api/v1/claims/" + claim.claimId() + "/evidence/" + evidence.evidenceId()).statusCode());
        HttpResponse<byte[]> adminDownload = getBytes(
                administrator,
                "/api/v1/admin/claims/" + claim.claimId() + "/evidence/" + evidence.evidenceId(),
                administratorBearer);
        assertEquals(200, adminDownload.statusCode());
        assertTrue(java.util.Arrays.equals(pdf, adminDownload.body()));

        HttpResponse<String> underReview = patchJson(
                administrator,
                "/api/v1/admin/claims/" + claim.claimId() + "/status",
                fetchCsrf(administrator),
                new ClaimDecisionRequest(ClaimStatus.UNDER_REVIEW, null),
                administratorBearer);
        assertEquals(200, underReview.statusCode(), underReview.body());

        HttpResponse<String> requestInfo = patchJson(
                administrator,
                "/api/v1/admin/claims/" + claim.claimId() + "/status",
                fetchCsrf(administrator),
                new ClaimDecisionRequest(ClaimStatus.ADDITIONAL_INFO_REQUESTED, "Please describe the attached mark."),
                administratorBearer);
        assertEquals(200, requestInfo.statusCode(), requestInfo.body());
        assertTrue(requestInfo.body().contains("\"status\":\"ADDITIONAL_INFO_REQUESTED\""));

        HttpResponse<String> response = postJson(
                claimant,
                "/api/v1/claims/" + claim.claimId() + "/responses",
                fetchCsrf(claimant),
                new ClaimantResponseRequest("The mark is on the underside of the larger key."),
                null);
        assertEquals(200, response.statusCode(), response.body());
        ClaimDetailsResponse updated = objectMapper.readValue(response.body(), ClaimDetailsResponse.class);
        assertEquals("PENDING", updated.status());
        assertEquals(1, updated.claimantResponses().size());
        assertTrue(updated.claimantResponses().getFirst().responseText().contains("underside"));
        assertEquals(4, updated.statusHistory().size());
        assertEquals(1, updated.evidence().size());
    }

    @Test
    void rejectsInvalidDuplicateOwnAndUnpublishedClaimsAndAllowsResubmissionAfterRejection()
            throws Exception {
        long reportId = createFoundReport("FINDER_HELD", null, true);
        assertEquals(400, submitClaim(claimant, reportId, "too short").statusCode());
        assertEquals(404, submitClaim(claimant, Long.MAX_VALUE, "This report identifier does not exist.").statusCode());
        assertEquals(409, submitClaim(reporter, reportId, "I reported this item and own it.").statusCode());

        long unpublished = createFoundReport("FINDER_HELD", null, false);
        assertEquals(409, submitClaim(claimant, unpublished, "This item has not been published yet.").statusCode());

        HttpResponse<String> created = submitClaim(claimant, reportId, "The key ring has a distinctive blue mark.");
        assertEquals(201, created.statusCode(), created.body());
        ClaimDetailsResponse claim = objectMapper.readValue(created.body(), ClaimDetailsResponse.class);
        HttpResponse<String> duplicate = submitClaim(
                claimant,
                reportId,
                "I am attempting to submit a second active claim.");
        assertEquals(409, duplicate.statusCode());
        assertTrue(duplicate.body().contains("DUPLICATE_ACTIVE_CLAIM"));

        HttpResponse<String> rejected = patchJson(
                administrator,
                "/api/v1/admin/claims/" + claim.claimId() + "/status",
                fetchCsrf(administrator),
                new ClaimDecisionRequest(ClaimStatus.REJECTED, "The ownership details did not match."),
                administratorBearer);
        assertEquals(200, rejected.statusCode(), rejected.body());
        assertTrue(rejected.body().contains("\"status\":\"REJECTED\""));
        assertEquals(409, patchJson(
                administrator,
                "/api/v1/admin/claims/" + claim.claimId() + "/status",
                fetchCsrf(administrator),
                new ClaimDecisionRequest(ClaimStatus.APPROVED, "A terminal claim cannot be reopened."),
                administratorBearer).statusCode());

        HttpResponse<String> resubmitted = submitClaim(
                claimant,
                reportId,
                "I have additional ownership information for this item.");
        assertEquals(201, resubmitted.statusCode(), resubmitted.body());
        ClaimDetailsResponse secondClaim = objectMapper.readValue(resubmitted.body(), ClaimDetailsResponse.class);
        assertEquals("PENDING", secondClaim.status());
        assertEquals(200, postJson(
                claimant,
                "/api/v1/claims/" + secondClaim.claimId() + "/cancel",
                fetchCsrf(claimant),
                null,
                null).statusCode());
        assertEquals(409, postJson(
                claimant,
                "/api/v1/claims/" + secondClaim.claimId() + "/responses",
                fetchCsrf(claimant),
                new ClaimantResponseRequest("There was no additional information request."),
                null).statusCode());
    }

    @Test
    void approvalReservesTheItemAndRejectsClaimantSelfReview() throws Exception {
        long reportId = createFoundReport("FINDER_HELD", null, true);
        ClaimDetailsResponse first = objectMapper.readValue(
                submitClaim(claimant, reportId, "The item has a unique scratch below its label.").body(),
                ClaimDetailsResponse.class);
        ClaimDetailsResponse second = objectMapper.readValue(
                submitClaim(secondClaimant, reportId, "The item has my initials on the inner surface.").body(),
                ClaimDetailsResponse.class);

        ClaimDetailsResponse administratorClaim = objectMapper.readValue(
                submitClaim(
                        administrator,
                        reportId,
                        "The item has a unique matching identifier in my records.").body(),
                ClaimDetailsResponse.class);
        assertEquals(403, patchJson(
                administrator,
                "/api/v1/admin/claims/" + administratorClaim.claimId() + "/status",
                fetchCsrf(administrator),
                new ClaimDecisionRequest(ClaimStatus.UNDER_REVIEW, null),
                administratorBearer).statusCode());
        assertTrue(get(
                administrator,
                "/api/v1/admin/claims/" + administratorClaim.claimId(),
                administratorBearer).body().contains("\"status\":\"PENDING\""));

        HttpResponse<String> approved = patchJson(
                administrator,
                "/api/v1/admin/claims/" + first.claimId() + "/status",
                fetchCsrf(administrator),
                new ClaimDecisionRequest(ClaimStatus.APPROVED, "Ownership details were verified."),
                administratorBearer);
        assertEquals(200, approved.statusCode(), approved.body());
        assertTrue(approved.body().contains("\"status\":\"APPROVED\""));
        assertEquals("RESERVED_FOR_COLLECTION", jdbc.queryForObject(
                "SELECT found_item_status FROM found_report_details WHERE report_id = ?",
                String.class,
                reportId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM item_state_history
                WHERE found_report_id = ? AND from_state = 'AVAILABLE'
                  AND to_state = 'RESERVED_FOR_COLLECTION'
                """,
                Integer.class,
                reportId));
        assertEquals(409, patchJson(
                administrator,
                "/api/v1/admin/claims/" + second.claimId() + "/status",
                fetchCsrf(administrator),
                new ClaimDecisionRequest(ClaimStatus.APPROVED, "The item has already been reserved."),
                administratorBearer).statusCode());
        assertEquals(409, submitClaim(
                claimant,
                reportId,
                "Another claim after approval is not permitted.").statusCode());
        assertEquals(200, postJson(
                administrator,
                "/api/v1/claims/" + administratorClaim.claimId() + "/cancel",
                fetchCsrf(administrator),
                null,
                administratorBearer).statusCode());
    }

    @Test
    void adminSafekeepingEventsSetAvailabilityAndKeepAppendOnlyHistory() throws Exception {
        long reportId = createFoundReport("DESIGNATED_OFFICE", null, false);
        assertEquals(200, get(administrator, "/api/v1/admin/storage-locations", administratorBearer).statusCode());
        assertEquals(200, get(newBrowser(), "/api/v1/storage-arrangements").statusCode());
        assertTrue(get(newBrowser(), "/api/v1/storage-locations").body().contains("Workflow Test Storage"));
        HttpResponse<String> storageUpdated = putJson(
                administrator,
                "/api/v1/admin/storage-locations/" + storageLocationId,
                fetchCsrf(administrator),
                new StorageLocationRequest(
                        "WORKFLOW-UPDATED",
                        "Workflow Test Storage Updated",
                        campusLocationId,
                        true),
                administratorBearer);
        assertEquals(200, storageUpdated.statusCode(), storageUpdated.body());

        HttpResponse<String> initial = get(
                administrator,
                "/api/v1/admin/found-reports/" + reportId + "/safekeeping",
                administratorBearer);
        assertEquals(200, initial.statusCode(), initial.body());
        SafekeepingDetailsResponse initialDetails = objectMapper.readValue(
                initial.body(),
                SafekeepingDetailsResponse.class);
        assertEquals("AWAITING_STORAGE", initialDetails.foundItemStatus());
        assertEquals("REPORTED", initialDetails.currentCustody().eventType());

        HttpResponse<String> denied = postJson(
                claimant,
                "/api/v1/admin/found-reports/" + reportId + "/safekeeping/events",
                fetchCsrf(claimant),
                depositRequest(null, administratorId, initialDetails.currentCustody().occurredAt()),
                null);
        assertEquals(403, denied.statusCode());

        assertEquals(400, postJson(
                administrator,
                "/api/v1/admin/found-reports/" + reportId + "/safekeeping/events",
                fetchCsrf(administrator),
                depositRequest(null, administratorId, initialDetails.currentCustody().occurredAt()),
                administratorBearer).statusCode());
        assertEquals(400, postJson(
                administrator,
                "/api/v1/admin/found-reports/" + reportId + "/safekeeping/events",
                fetchCsrf(administrator),
                depositRequest(storageLocationId, claimantId, initialDetails.currentCustody().occurredAt()),
                administratorBearer).statusCode());
        assertEquals(409, postJson(
                administrator,
                "/api/v1/admin/found-reports/" + reportId + "/safekeeping/events",
                fetchCsrf(administrator),
                new CustodyEventRequest(
                        edu.university.lostfound.safekeeping.CustodyEventType.TRANSFERRED,
                        "DESIGNATED_OFFICE",
                        storageLocationId,
                        administratorId,
                        "Invalid transfer before deposit.",
                        initialDetails.currentCustody().occurredAt()),
                administratorBearer).statusCode());
        HttpResponse<String> lifecycleOnlyEvent = postJson(
                administrator,
                "/api/v1/admin/found-reports/" + reportId + "/safekeeping/events",
                fetchCsrf(administrator),
                new CustodyEventRequest(
                        edu.university.lostfound.safekeeping.CustodyEventType.REPORTED,
                        "DESIGNATED_OFFICE",
                        storageLocationId,
                        administratorId,
                        "Manual lifecycle events are not accepted.",
                        initialDetails.currentCustody().occurredAt()),
                administratorBearer);
        assertEquals(400, lifecycleOnlyEvent.statusCode(), lifecycleOnlyEvent.body());
        assertTrue(lifecycleOnlyEvent.body().contains("INVALID_CUSTODY_EVENT_TYPE"));
        assertEquals(400, patchJson(
                administrator,
                "/api/v1/admin/found-reports/" + reportId + "/safekeeping/availability",
                fetchCsrf(administrator),
                new FoundAvailabilityRequest(
                        edu.university.lostfound.safekeeping.FoundItemStatus.AVAILABLE,
                        "No custody record has been completed."),
                administratorBearer).statusCode());

        HttpResponse<String> deposited = postJson(
                administrator,
                "/api/v1/admin/found-reports/" + reportId + "/safekeeping/events",
                fetchCsrf(administrator),
                depositRequest(storageLocationId, administratorId, initialDetails.currentCustody().occurredAt()),
                administratorBearer);
        assertEquals(200, deposited.statusCode(), deposited.body());
        SafekeepingDetailsResponse depositedDetails = objectMapper.readValue(
                deposited.body(),
                SafekeepingDetailsResponse.class);
        assertEquals("AVAILABLE", depositedDetails.foundItemStatus());
        assertEquals(2, depositedDetails.custodyHistory().size());
        assertEquals(storageLocationId, depositedDetails.currentCustody().storageLocationId());
        assertEquals(2, depositedDetails.availabilityHistory().size());

        assertEquals(200, postJson(
                administrator,
                "/api/v1/admin/found-reports/" + reportId + "/safekeeping/events",
                fetchCsrf(administrator),
                new CustodyEventRequest(
                        edu.university.lostfound.safekeeping.CustodyEventType.TRANSFERRED,
                        "UNATTENDED_COLLECTION_POINT",
                        storageLocationId,
                        null,
                        "Moved to the monitored collection point.",
                        depositedDetails.currentCustody().occurredAt()),
                administratorBearer).statusCode());

        assertEquals(204, delete(
                administrator,
                "/api/v1/admin/storage-locations/" + storageLocationId,
                fetchCsrf(administrator),
                administratorBearer).statusCode());
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "DELETE FROM storage_locations WHERE storage_location_id = ?",
                storageLocationId));
        HttpResponse<String> afterTransfer = get(
                administrator,
                "/api/v1/admin/found-reports/" + reportId + "/safekeeping",
                administratorBearer);
        assertEquals(200, afterTransfer.statusCode());
        assertTrue(afterTransfer.body().contains("Moved to the monitored collection point."));
        assertFalse(get(newBrowser(), "/api/v1/storage-locations").body().contains("Workflow Test Storage Updated"));
    }

    @Test
    void safekeepingCannotOverrideClaimOrHandoverStatesAndActiveClaimsBlockSuspension() throws Exception {
        long reportId = createFoundReport("FINDER_HELD", null, true);
        ClaimDetailsResponse claim = objectMapper.readValue(
                submitClaim(claimant, reportId, "The found item contains an identifying mark.").body(),
                ClaimDetailsResponse.class);

        assertEquals(409, patchJson(
                administrator,
                "/api/v1/admin/found-reports/" + reportId + "/safekeeping/availability",
                fetchCsrf(administrator),
                new FoundAvailabilityRequest(
                        edu.university.lostfound.safekeeping.FoundItemStatus.AWAITING_STORAGE,
                        "Temporarily moving this item into storage."),
                administratorBearer).statusCode());

        for (edu.university.lostfound.safekeeping.FoundItemStatus protectedStatus : List.of(
                edu.university.lostfound.safekeeping.FoundItemStatus.RESERVED_FOR_COLLECTION,
                edu.university.lostfound.safekeeping.FoundItemStatus.RETURNED)) {
            HttpResponse<String> response = patchJson(
                    administrator,
                    "/api/v1/admin/found-reports/" + reportId + "/safekeeping/availability",
                    fetchCsrf(administrator),
                    new FoundAvailabilityRequest(protectedStatus, "Only claim approval or handover may set this."),
                    administratorBearer);
            assertEquals(409, response.statusCode());
        }

        assertEquals(200, patchJson(
                administrator,
                "/api/v1/admin/claims/" + claim.claimId() + "/status",
                fetchCsrf(administrator),
                new ClaimDecisionRequest(ClaimStatus.REJECTED, "Synthetic claim rejected for state test."),
                administratorBearer).statusCode());
        assertEquals(200, patchJson(
                administrator,
                "/api/v1/admin/found-reports/" + reportId + "/safekeeping/availability",
                fetchCsrf(administrator),
                new FoundAvailabilityRequest(
                        edu.university.lostfound.safekeeping.FoundItemStatus.AWAITING_STORAGE,
                        "The item needs a fresh storage check."),
                administratorBearer).statusCode());
        HttpResponse<String> restored = patchJson(
                administrator,
                "/api/v1/admin/found-reports/" + reportId + "/safekeeping/availability",
                fetchCsrf(administrator),
                new FoundAvailabilityRequest(
                        edu.university.lostfound.safekeeping.FoundItemStatus.AVAILABLE,
                        "The existing custody details were re-verified."),
                administratorBearer);
        assertEquals(200, restored.statusCode(), restored.body());
        assertTrue(restored.body().contains("\"foundItemStatus\":\"AVAILABLE\""));
        assertEquals(3, objectMapper.readValue(restored.body(), SafekeepingDetailsResponse.class)
                .availabilityHistory().size());
    }

    private long createFoundReport(String arrangement, Long storageId, boolean publish) throws Exception {
        HttpResponse<String> created = postJson(
                reporter,
                "/api/v1/reports/found",
                fetchCsrf(reporter),
                new FoundReportRequest(
                        "Workflow test found item",
                        "Synthetic test report for claim and custody integration tests.",
                        categoryId,
                        campusLocationId,
                        "Test library entrance",
                        LocalDateTime.now(ZoneOffset.UTC).minusHours(1),
                        arrangement,
                        storageId,
                        "A synthetic identifying mark for test verification."),
                null);
        assertEquals(201, created.statusCode(), created.body());
        OwnedReportResponse report = objectMapper.readValue(created.body(), OwnedReportResponse.class);
        reportIds.add(report.reportId());
        if (publish) {
            HttpResponse<String> published = patchJson(
                    administrator,
                    "/api/v1/admin/reports/" + report.reportId() + "/moderation",
                    fetchCsrf(administrator),
                    new ModerationRequest("PUBLISHED", "Synthetic test report approved for workflow testing."),
                    administratorBearer);
            assertEquals(204, published.statusCode(), published.body());
        }
        return report.reportId();
    }

    private HttpResponse<String> submitClaim(BrowserSession session, long foundReportId, String details)
            throws Exception {
        String displayName = objectMapper.readTree(
                        get(session, "/api/v1/users/me", session == administrator ? administratorBearer : null).body())
                .path("displayName").asText();
        return postJson(
                session,
                "/api/v1/claims",
                fetchCsrf(session),
                new ClaimSubmissionRequest(foundReportId, details, true, displayName),
                session == administrator ? administratorBearer : null);
    }

    private CustodyEventRequest depositRequest(Long locationId, Long custodianId, LocalDateTime occurredAt) {
        return new CustodyEventRequest(
                edu.university.lostfound.safekeeping.CustodyEventType.DEPOSITED,
                "DESIGNATED_OFFICE",
                locationId,
                custodianId,
                "Item received at the designated office.",
                occurredAt);
    }

    private BrowserSession registerAndLogin(String label) throws Exception {
        String email = newEmail(label);
        BrowserSession browser = newBrowser();
        HttpResponse<String> registered = postJson(
                browser,
                "/api/v1/auth/register",
                fetchCsrf(browser),
                new RegisterRequest(email, "Workflow " + label, TEST_PASSWORD),
                null);
        assertEquals(201, registered.statusCode(), registered.body());
        assertEquals(200, postJson(
                browser,
                "/api/v1/auth/login",
                fetchCsrf(browser),
                new LoginRequest(email, TEST_PASSWORD),
                null).statusCode());
        return browser;
    }

    private long userId(String label) {
        return users.findByEmail(newEmailFor(label)).orElseThrow().userId();
    }

    private String newEmailFor(String label) {
        return emailPrefix + "-" + label + "@example.test";
    }

    private String newEmail(String label) {
        String email = newEmailFor(label);
        testEmails.add(email);
        return email;
    }

    private BrowserSession newBrowser() {
        CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        HttpClient client = HttpClient.newBuilder()
                .cookieHandler(cookies)
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        return new BrowserSession(client, cookies);
    }

    private String fetchCsrf(BrowserSession browser) throws Exception {
        HttpResponse<String> response = send(browser, "GET", "/api/v1/auth/csrf", null, null, null);
        assertEquals(204, response.statusCode());
        return browser.cookies().getCookieStore().getCookies().stream()
                .filter(cookie -> "XSRF-TOKEN".equals(cookie.getName()))
                .map(HttpCookie::getValue)
                .findFirst()
                .orElseThrow(() -> new AssertionError("CSRF cookie was not set."));
    }

    private HttpResponse<String> get(BrowserSession browser, String path) throws Exception {
        return get(browser, path, null);
    }

    private HttpResponse<String> get(BrowserSession browser, String path, String bearerToken) throws Exception {
        return send(browser, "GET", path, null, null, bearerToken);
    }

    private HttpResponse<byte[]> getBytes(BrowserSession browser, String path, String bearerToken) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path))
                .header("Accept", "application/octet-stream")
                .GET();
        if (bearerToken != null) {
            request.header("Authorization", "Bearer " + bearerToken);
        }
        return browser.client().send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private HttpResponse<String> postJson(
            BrowserSession browser,
            String path,
            String csrf,
            Object body,
            String bearerToken) throws Exception {
        String json = body == null ? null : objectMapper.writeValueAsString(body);
        return send(browser, "POST", path, csrf, json, bearerToken);
    }

    private HttpResponse<String> patchJson(
            BrowserSession browser,
            String path,
            String csrf,
            Object body,
            String bearerToken) throws Exception {
        return send(browser, "PATCH", path, csrf, objectMapper.writeValueAsString(body), bearerToken);
    }

    private HttpResponse<String> putJson(
            BrowserSession browser,
            String path,
            String csrf,
            Object body,
            String bearerToken) throws Exception {
        return send(browser, "PUT", path, csrf, objectMapper.writeValueAsString(body), bearerToken);
    }

    private HttpResponse<String> delete(
            BrowserSession browser,
            String path,
            String csrf,
            String bearerToken) throws Exception {
        return send(browser, "DELETE", path, csrf, null, bearerToken);
    }

    private HttpResponse<String> postMultipart(
            BrowserSession browser,
            String path,
            String csrf,
            String filename,
            String mediaType,
            byte[] file,
            String bearerToken) throws Exception {
        String boundary = "----lostfound-" + UUID.randomUUID();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n"
                + "Content-Type: " + mediaType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(file);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path))
                .header("Accept", "application/json")
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .header("X-XSRF-TOKEN", csrf)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()));
        if (bearerToken != null) {
            request.header("Authorization", "Bearer " + bearerToken);
        }
        return browser.client().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> send(
            BrowserSession browser,
            String method,
            String path,
            String csrf,
            String body,
            String bearerToken) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path))
                .header("Accept", "application/json");
        if (body != null) {
            request.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body));
        } else {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        }
        if (csrf != null) {
            request.header("X-XSRF-TOKEN", csrf);
        }
        if (bearerToken != null) {
            request.header("Authorization", "Bearer " + bearerToken);
        }
        return browser.client().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }

    private record BrowserSession(HttpClient client, CookieManager cookies) {
    }
}
