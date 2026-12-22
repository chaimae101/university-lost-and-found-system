package edu.university.lostfound.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import edu.university.lostfound.auth.AuthUser;
import edu.university.lostfound.auth.LoginRequest;
import edu.university.lostfound.auth.RegisterRequest;
import edu.university.lostfound.auth.UserRepository;
import edu.university.lostfound.claims.ClaimDecisionRequest;
import edu.university.lostfound.claims.ClaimDeclarationTemplateResponse;
import edu.university.lostfound.claims.ClaimDetailsResponse;
import edu.university.lostfound.claims.ClaimStatus;
import edu.university.lostfound.claims.ClaimSubmissionRequest;
import edu.university.lostfound.handovers.CompleteHandoverRequest;
import edu.university.lostfound.handovers.CreateHandoverRequest;
import edu.university.lostfound.handovers.HandoverDetailsResponse;
import edu.university.lostfound.matches.MatchingRecomputeScheduler;
import edu.university.lostfound.reports.FoundReportRequest;
import edu.university.lostfound.reports.LostReportRequest;
import edu.university.lostfound.reports.ModerationRequest;
import edu.university.lostfound.reports.OwnedReportResponse;
import edu.university.lostfound.reports.UpdateReportRequest;
import edu.university.lostfound.safekeeping.CustodyEventRequest;
import edu.university.lostfound.safekeeping.CustodyEventResponse;
import edu.university.lostfound.safekeeping.CustodyEventType;
import edu.university.lostfound.safekeeping.FoundAvailabilityRequest;
import edu.university.lostfound.safekeeping.FoundItemStatus;
import edu.university.lostfound.safekeeping.SafekeepingDetailsResponse;
import edu.university.lostfound.security.JwtTokenService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Covers the administrative review context, publishing validation, explicit
 * unknown locations, the claimant declaration, physical custody changes during
 * active claims, and availability-rule explanations.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ReviewDeclarationAndCustodyIntegrationTest {

    private static final String PASSWORD = "Review Workflow Password 92!";
    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/p9sAAAAASUVORK5CYII=");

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
    private MatchingRecomputeScheduler matchingRecompute;

    private String emailPrefix;
    private final List<String> testEmails = new ArrayList<>();
    private final List<Long> reportIds = new ArrayList<>();
    private final List<Long> storageLocationIds = new ArrayList<>();
    private final List<Long> campusLocationIds = new ArrayList<>();

    private BrowserSession reporter;
    private BrowserSession claimant;
    private BrowserSession otherUser;
    private BrowserSession staff;
    private BrowserSession administrator;
    private long reporterId;
    private long claimantId;
    private long otherUserId;
    private long staffId;
    private long administratorId;
    private long categoryId;
    private long campusLocationId;
    private long storageLocationId;
    private String administratorBearer;
    private String staffBearer;

    @BeforeEach
    void createActorsAndReferenceData() throws Exception {
        emailPrefix = "review-it-" + UUID.randomUUID();
        testEmails.clear();
        reportIds.clear();
        storageLocationIds.clear();
        campusLocationIds.clear();

        reporter = registerAndLogin("reporter");
        claimant = registerAndLogin("claimant");
        otherUser = registerAndLogin("other");
        staff = registerAndLogin("staff");
        administrator = registerAndLogin("admin");
        reporterId = userId("reporter");
        claimantId = userId("claimant");
        otherUserId = userId("other");
        staffId = userId("staff");
        administratorId = userId("admin");

        users.assignRole(staffId, "STAFF", administratorId);
        staffBearer = jwtTokens.issue(users.findById(staffId).orElseThrow()).value();
        staff = newBrowser();
        fetchCsrf(staff);
        users.assignRole(administratorId, "ADMIN", administratorId);
        administratorBearer = jwtTokens.issue(users.findById(administratorId).orElseThrow()).value();
        administrator = newBrowser();
        fetchCsrf(administrator);

        categoryId = jdbc.queryForObject(
                "SELECT category_id FROM categories WHERE category_code = 'OTHER'", Long.class);
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
        jdbc.update(
                "INSERT INTO campus_locations (location_code, display_name) VALUES (?, ?)",
                "REVIEW-" + suffix, "Review Test Campus");
        campusLocationId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        campusLocationIds.add(campusLocationId);
        jdbc.update(
                """
                INSERT INTO storage_locations (location_code, display_name, campus_location_id)
                VALUES (?, ?, ?)
                """,
                "REVIEW-STORAGE-" + suffix, "Review Test Storage", campusLocationId);
        storageLocationId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        storageLocationIds.add(storageLocationId);
    }

    @AfterEach
    void cleanFixtures() {
        for (Long reportId : reportIds) {
            List<Long> claimIds = jdbc.queryForList(
                    "SELECT claim_id FROM claims WHERE found_report_id = ?", Long.class, reportId);
            for (Long claimId : claimIds) {
                jdbc.update(
                        "DELETE FROM handover_status_history WHERE handover_id IN (SELECT handover_id FROM handover_records WHERE claim_id = ?)",
                        claimId);
                jdbc.update("DELETE FROM handover_records WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM notifications WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM audit_logs WHERE resource_type = 'CLAIM' AND resource_id = ?", claimId);
                jdbc.update("DELETE FROM claimant_responses WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM claim_evidence WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM claim_status_history WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM claim_declarations WHERE claim_id = ?", claimId);
                jdbc.update("DELETE FROM claims WHERE claim_id = ?", claimId);
            }
            List<Long> suggestionIds = jdbc.queryForList(
                    "SELECT suggestion_id FROM match_suggestions WHERE lost_report_id = ? OR found_report_id = ?",
                    Long.class, reportId, reportId);
            for (Long suggestionId : suggestionIds) {
                jdbc.update("DELETE FROM notifications WHERE suggestion_id = ?", suggestionId);
                jdbc.update("DELETE FROM match_review_history WHERE suggestion_id = ?", suggestionId);
                jdbc.update("DELETE FROM match_factors WHERE suggestion_id = ?", suggestionId);
                jdbc.update("DELETE FROM match_dismissals WHERE suggestion_id = ?", suggestionId);
                jdbc.update("DELETE FROM match_suggestions WHERE suggestion_id = ?", suggestionId);
            }
            jdbc.update("DELETE FROM notifications WHERE report_id = ?", reportId);
            jdbc.update(
                    "DELETE FROM audit_logs WHERE resource_type IN ('REPORT', 'SAFEKEEPING') AND resource_id = ?",
                    reportId);
            jdbc.update("DELETE FROM handover_records WHERE found_report_id = ?", reportId);
            jdbc.update("DELETE FROM custody_events WHERE found_report_id = ?", reportId);
            jdbc.update("DELETE FROM item_state_history WHERE found_report_id = ?", reportId);
            jdbc.update("DELETE FROM lost_recovery_history WHERE lost_report_id = ?", reportId);
            jdbc.update("DELETE FROM report_status_history WHERE report_id = ?", reportId);
            jdbc.update("DELETE FROM item_images WHERE report_id = ?", reportId);
            jdbc.update("DELETE FROM found_report_details WHERE report_id = ?", reportId);
            jdbc.update("DELETE FROM lost_report_details WHERE report_id = ?", reportId);
            jdbc.update("DELETE FROM item_reports WHERE report_id = ?", reportId);
        }
        for (Long storageId : storageLocationIds) {
            jdbc.update("DELETE FROM storage_locations WHERE storage_location_id = ?", storageId);
        }
        for (Long campusId : campusLocationIds) {
            jdbc.update("DELETE FROM campus_locations WHERE location_id = ?", campusId);
        }
        for (String email : testEmails) {
            List<Long> ids = jdbc.queryForList("SELECT user_id FROM users WHERE email = ?", Long.class, email);
            for (Long id : ids) {
                jdbc.update("DELETE FROM notifications WHERE recipient_id = ?", id);
                jdbc.update("DELETE FROM audit_logs WHERE actor_id = ?", id);
                jdbc.update("DELETE FROM revoked_tokens WHERE user_id = ?", id);
                jdbc.update("DELETE FROM user_roles WHERE user_id = ? OR assigned_by = ?", id, id);
                jdbc.update("DELETE FROM users WHERE user_id = ?", id);
            }
        }
    }

    @Test
    void unknownLocationIsStoredExplicitlyValidatedAndPublished() throws Exception {
        LocalDateTime occurredAt = LocalDateTime.now(ZoneOffset.UTC).minusHours(2);

        HttpResponse<String> unknownLost = postJson(
                reporter,
                "/api/v1/reports/lost",
                fetchCsrf(reporter),
                new LostReportRequest(
                        "Silver key ring with blue tag",
                        "Silver key ring with a round blue tag and three keys.",
                        categoryId,
                        null,
                        "",
                        occurredAt,
                        "Blue tag has a faded number.",
                        true),
                null);
        assertEquals(201, unknownLost.statusCode(), unknownLost.body());
        OwnedReportResponse lost = objectMapper.readValue(unknownLost.body(), OwnedReportResponse.class);
        reportIds.add(lost.reportId());
        assertTrue(lost.eventLocationUnknown());
        assertNull(lost.eventLocationDescription());
        assertEquals(1, jdbc.queryForObject(
                "SELECT event_location_unknown FROM item_reports WHERE report_id = ?",
                Boolean.class, lost.reportId()) ? 1 : 0);
        assertNull(jdbc.queryForObject(
                "SELECT event_location_description FROM item_reports WHERE report_id = ?",
                String.class, lost.reportId()));

        HttpResponse<String> unknownFound = postJson(
                reporter,
                "/api/v1/reports/found",
                fetchCsrf(reporter),
                new FoundReportRequest(
                        "Silver key ring with blue tag",
                        "Silver key ring with a round blue tag and three keys.",
                        categoryId,
                        null,
                        null,
                        occurredAt.plusHours(1),
                        "FINDER_HELD",
                        null,
                        "Found near the main entrance.",
                        false,
                        true),
                null);
        assertEquals(201, unknownFound.statusCode(), unknownFound.body());
        OwnedReportResponse found = objectMapper.readValue(unknownFound.body(), OwnedReportResponse.class);
        reportIds.add(found.reportId());
        assertTrue(found.eventLocationUnknown());
        assertNull(found.eventLocationDescription());
        assertEquals("AVAILABLE", found.foundItemStatus());

        HttpResponse<String> conflicting = postJson(
                reporter,
                "/api/v1/reports/lost",
                fetchCsrf(reporter),
                new LostReportRequest(
                        "Conflicting location",
                        "This report sends both an unknown flag and a location description.",
                        categoryId,
                        campusLocationId,
                        "Main Library",
                        occurredAt,
                        null,
                        true),
                null);
        assertEquals(400, conflicting.statusCode(), conflicting.body());
        assertTrue(conflicting.body().contains("INVALID_LOCATION_CHOICE"));

        HttpResponse<String> missingDescription = postJson(
                reporter,
                "/api/v1/reports/lost",
                fetchCsrf(reporter),
                new LostReportRequest(
                        "Missing location",
                        "This report has neither a location description nor an unknown flag.",
                        categoryId,
                        null,
                        "   ",
                        occurredAt,
                        null,
                        false),
                null);
        assertEquals(400, missingDescription.statusCode(), missingDescription.body());
        assertTrue(missingDescription.body().contains("LOCATION_DESCRIPTION_REQUIRED"));

        // An unknown location is complete enough to publish and is labelled clearly in review context.
        ReportReviewContextResponse submittedContext = reviewContext(lost.reportId(), staff, staffBearer);
        assertTrue(submittedContext.publishAllowed(), submittedContext.blockers().toString());
        assertTrue(submittedContext.publishChecks().stream()
                .anyMatch(check -> check.code().equals("LOCATION")
                        && check.passed()
                        && check.message().contains("marked as unknown")));
        assertEquals(204, patchModeration(lost.reportId(), staff, staffBearer).statusCode());

        HttpResponse<String> publicDetail = get(newBrowser(), "/api/v1/items/" + lost.reportId());
        assertEquals(200, publicDetail.statusCode(), publicDetail.body());
        JsonNode publicJson = objectMapper.readTree(publicDetail.body());
        assertTrue(publicJson.path("eventLocationUnknown").asBoolean());
        assertTrue(publicJson.path("eventLocationDescription").isNull());

        // Updating to a known location clears the unknown flag; sending both is rejected.
        HttpResponse<String> updated = putJson(
                reporter,
                "/api/v1/reports/" + lost.reportId(),
                fetchCsrf(reporter),
                new UpdateReportRequest(
                        "Silver key ring with blue tag",
                        "Silver key ring with a round blue tag and three keys.",
                        categoryId,
                        campusLocationId,
                        "Main Library entrance",
                        occurredAt,
                        "Blue tag has a faded number.",
                        null,
                        null,
                        null,
                        false),
                null);
        assertEquals(200, updated.statusCode(), updated.body());
        OwnedReportResponse updatedReport = objectMapper.readValue(updated.body(), OwnedReportResponse.class);
        assertFalse(updatedReport.eventLocationUnknown());
        assertEquals("Main Library entrance", updatedReport.eventLocationDescription());
        assertEquals("IN_REVIEW", updatedReport.publicationStatus());
        assertEquals(404, get(newBrowser(), "/api/v1/items/" + lost.reportId()).statusCode());

        HttpResponse<String> badUpdate = putJson(
                reporter,
                "/api/v1/reports/" + lost.reportId(),
                fetchCsrf(reporter),
                new UpdateReportRequest(
                        "Silver key ring with blue tag",
                        "Silver key ring with a round blue tag and three keys.",
                        categoryId,
                        campusLocationId,
                        "Main Library entrance",
                        occurredAt,
                        null,
                        null,
                        null,
                        null,
                        true),
                null);
        assertEquals(400, badUpdate.statusCode(), badUpdate.body());
        assertTrue(badUpdate.body().contains("INVALID_LOCATION_CHOICE"));
    }

    @Test
    void claimantDeclarationAndReviewContextCaptureEverythingNeededForDecision() throws Exception {
        HttpResponse<String> lostCreated = postJson(
                otherUser,
                "/api/v1/reports/lost",
                fetchCsrf(otherUser),
                new LostReportRequest(
                        "Black leather wallet with silver clasp",
                        "Black leather wallet with a silver clasp and a stitched edge.",
                        categoryId,
                        campusLocationId,
                        "Review Test Campus entrance",
                        LocalDateTime.now(ZoneOffset.UTC).minusHours(2),
                        "Engraved initials inside the note slot.",
                        false),
                null);
        assertEquals(201, lostCreated.statusCode(), lostCreated.body());
        OwnedReportResponse lostReport = objectMapper.readValue(lostCreated.body(), OwnedReportResponse.class);
        reportIds.add(lostReport.reportId());
        long lostId = lostReport.reportId();
        long foundId = createFoundReport(
                "Black leather wallet with silver clasp",
                "Black leather wallet with a silver clasp and a stitched edge.",
                "FINDER_HELD",
                null,
                false).reportId();
        uploadImage(reporter, foundId, 0);
        long imageId = jdbc.queryForObject(
                "SELECT image_id FROM item_images WHERE report_id = ?", Long.class, foundId);

        // Administrators can inspect the uploaded photo even before publishing.
        HttpResponse<byte[]> staffPhoto = getBytes(staff, "/api/v1/reports/" + foundId + "/images/" + imageId, staffBearer);
        assertEquals(200, staffPhoto.statusCode());
        assertEquals("image/png", staffPhoto.headers().firstValue("content-type").orElse(""));
        assertTrue(staffPhoto.body().length > 20);
        HttpResponse<String> strangerPhoto = get(otherUser, "/api/v1/reports/" + foundId + "/images/" + imageId);
        assertEquals(404, strangerPhoto.statusCode(), strangerPhoto.body());
        assertEquals(404, get(newBrowser(), "/api/v1/items/" + foundId + "/images/" + imageId).statusCode());

        assertEquals(204, patchModeration(lostId, staff, staffBearer).statusCode());
        assertEquals(204, patchModeration(foundId, staff, staffBearer).statusCode());
        matchingRecompute.awaitIdle(15_000);

        HttpResponse<String> templateResponse = get(claimant, "/api/v1/claims/declaration");
        assertEquals(200, templateResponse.statusCode(), templateResponse.body());
        ClaimDeclarationTemplateResponse template = objectMapper.readValue(
                templateResponse.body(), ClaimDeclarationTemplateResponse.class);
        assertEquals("2026-12-v1", template.version());
        assertTrue(template.paragraphs().size() >= 4);
        assertTrue(template.text().contains("belongs to me"));
        assertFalse(template.text().toLowerCase().contains("legally binding"));

        String privateDetails = "The wallet has a small scratch under the clasp and a bus pass inside.";
        HttpResponse<String> notAccepted = postJson(
                claimant,
                "/api/v1/claims",
                fetchCsrf(claimant),
                new ClaimSubmissionRequest(foundId, privateDetails, false, "Review claimant"),
                null);
        assertEquals(400, notAccepted.statusCode(), notAccepted.body());
        assertTrue(notAccepted.body().contains("CLAIM_DECLARATION_REQUIRED"));

        HttpResponse<String> wrongSignature = postJson(
                claimant,
                "/api/v1/claims",
                fetchCsrf(claimant),
                new ClaimSubmissionRequest(foundId, privateDetails, true, "Somebody Else"),
                null);
        assertEquals(400, wrongSignature.statusCode(), wrongSignature.body());
        assertTrue(wrongSignature.body().contains("CLAIM_SIGNATURE_MISMATCH"));

        HttpResponse<String> submitted = submitClaim(claimant, foundId, privateDetails);
        assertEquals(201, submitted.statusCode(), submitted.body());
        ClaimDetailsResponse claim = objectMapper.readValue(submitted.body(), ClaimDetailsResponse.class);
        assertNotNull(claim.declaration(), "Claim response must include the accepted declaration");
        assertEquals("Review claimant", claim.declaration().typedSignature());
        assertEquals("Review claimant", claim.declaration().claimantDisplayName());
        assertEquals("2026-12-v1", claim.declaration().declarationVersion());
        assertEquals(template.text(), claim.declaration().declarationText());
        assertNotNull(claim.declaration().acceptedAt());
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM claim_declarations WHERE claim_id = ? AND claimant_id = ? AND typed_signature = ?",
                Integer.class, claim.claimId(), claimantId, "Review claimant"));

        ClaimDetailsResponse ownClaim = objectMapper.readValue(
                get(claimant, "/api/v1/claims/" + claim.claimId()).body(), ClaimDetailsResponse.class);
        assertEquals("Review claimant", ownClaim.declaration().typedSignature());

        // The full claim context gives administrators the report, photos, people, declaration, matches and custody.
        ClaimReviewContextResponse context = claimContext(claim.claimId(), administrator, administratorBearer);
        assertEquals(claim.claimId(), context.claim().claimId());
        assertEquals("Review claimant", context.claim().declaration().typedSignature());
        assertEquals("Review claimant", context.claimant().displayName());
        assertTrue(context.claimant().email().contains("claimant"));
        assertEquals("Review reporter", context.report().reporter().displayName());
        assertTrue(context.report().reporter().email().contains("reporter"));
        assertNotNull(context.report().categoryName());
        assertEquals(
                "Private identifying detail for the finder report.",
                context.report().report().privateIdentifiers());
        assertEquals(1, context.report().report().images().size());
        assertEquals(imageId, context.report().report().images().getFirst().imageId());
        assertNotNull(context.report().safekeeping());
        assertNotNull(context.report().safekeeping().currentCustody());
        assertTrue(context.report().matches().stream()
                .anyMatch(match -> match.lostReportId() == lostId && match.foundReportId() == foundId));
        assertTrue(context.report().publishAllowed());
        assertTrue(context.report().publishChecks().stream().anyMatch(check -> check.code().equals("PHOTO") && check.passed()));
        assertTrue(context.decisionChecks().stream()
                .anyMatch(check -> check.code().equals("CLAIM_DECLARATION") && check.passed()));
        assertTrue(context.decisionOpen());
        assertTrue(context.approvalAllowed(), context.approvalBlockers().toString());

        // Report review context is complete for staff; regular users are forbidden.
        ReportReviewContextResponse reportContext = reviewContext(foundId, staff, staffBearer);
        assertEquals(foundId, reportContext.report().reportId());
        assertEquals(1, reportContext.claims().size());
        assertEquals("Review reporter", reportContext.reporter().displayName());
        assertEquals("Review Test Campus", reportContext.locationName());
        assertTrue(reportContext.statusHistory().size() >= 2);
        assertEquals(403, get(claimant, "/api/v1/admin/reports/" + foundId + "/review-context").statusCode());
        assertEquals(403, get(claimant, "/api/v1/admin/claims/" + claim.claimId() + "/context").statusCode());

        // Approval reserves the item and the context reflects the closed decision.
        HttpResponse<String> approved = patchJson(
                administrator,
                "/api/v1/admin/claims/" + claim.claimId() + "/status",
                fetchCsrf(administrator),
                new ClaimDecisionRequest(ClaimStatus.APPROVED, "Ownership details match the finder report."),
                administratorBearer);
        assertEquals(200, approved.statusCode(), approved.body());
        ClaimReviewContextResponse afterApproval = claimContext(claim.claimId(), administrator, administratorBearer);
        assertFalse(afterApproval.decisionOpen());
        assertFalse(afterApproval.approvalAllowed());
        assertEquals("RESERVED_FOR_COLLECTION", afterApproval.report().report().foundItemStatus());
    }

    @Test
    void publishingIsBlockedUntilReportAndCustodyAreComplete() throws Exception {
        long foundId = createFoundReport(
                "Black umbrella with wooden handle",
                "Plain black folding umbrella with a curved wooden handle.",
                "DESIGNATED_OFFICE",
                null,
                false).reportId();
        uploadImage(reporter, foundId, 0);

        ReportReviewContextResponse before = reviewContext(foundId, staff, staffBearer);
        assertFalse(before.publishAllowed());
        assertTrue(before.blockers().stream().anyMatch(message -> message.contains("storage location or custodian")));
        assertTrue(before.publishChecks().stream().anyMatch(check -> check.code().equals("FOUND_AVAILABILITY")
                && !check.passed() && check.severity().equals("WARNING")));
        assertTrue(before.warnings().stream().anyMatch(message -> message.contains("awaiting storage")));

        HttpResponse<String> blockedPublish = patchJson(
                staff,
                "/api/v1/admin/reports/" + foundId + "/moderation",
                fetchCsrf(staff),
                new ModerationRequest("PUBLISHED", "Attempt to publish before custody is complete."),
                staffBearer);
        assertEquals(409, blockedPublish.statusCode(), blockedPublish.body());
        assertTrue(blockedPublish.body().contains("REPORT_INCOMPLETE"));
        assertEquals("SUBMITTED", publicationStatus(foundId));

        // Recording the deposit with a storage location and custodian resolves the blockers.
        SafekeepingDetailsResponse initial = getSafekeeping(administrator, foundId);
        CustodyEventResponse initialCustody = initial.currentCustody();
        assertEquals("AWAITING_STORAGE", initial.foundItemStatus());
        assertEquals("REPORTED", initialCustody.eventType());
        assertNull(initialCustody.previousArrangementId());

        HttpResponse<String> deposited = postCustodyEvent(
                administrator,
                foundId,
                new CustodyEventRequest(
                        CustodyEventType.DEPOSITED,
                        "DESIGNATED_OFFICE",
                        storageLocationId,
                        administratorId,
                        "Item received at the campus property desk.",
                        initialCustody.occurredAt()),
                administratorBearer);
        assertEquals(200, deposited.statusCode(), deposited.body());
        SafekeepingDetailsResponse afterDeposit = objectMapper.readValue(deposited.body(), SafekeepingDetailsResponse.class);
        assertEquals("AVAILABLE", afterDeposit.foundItemStatus());
        assertEquals(2, afterDeposit.custodyHistory().size());
        CustodyEventResponse first = afterDeposit.custodyHistory().get(0);
        CustodyEventResponse second = afterDeposit.custodyHistory().get(1);
        assertNull(first.previousArrangementId());
        assertEquals(first.arrangementId(), second.previousArrangementId());
        assertEquals("DESIGNATED_OFFICE", second.previousArrangementCode());
        assertNull(second.previousStorageLocationId());
        assertNull(second.previousCustodianUserId());
        assertNull(second.previousCustodianDisplayName());
        assertEquals(storageLocationId, second.storageLocationId());
        assertEquals(administratorId, second.custodianUserId());
        assertEquals("Review admin", second.recordedByName());
        assertFalse(afterDeposit.activeClaimExists());

        ReportReviewContextResponse ready = reviewContext(foundId, staff, staffBearer);
        assertTrue(ready.publishAllowed(), ready.blockers().toString());
        assertTrue(ready.blockers().isEmpty());
        assertEquals(204, patchJson(
                staff,
                "/api/v1/admin/reports/" + foundId + "/moderation",
                fetchCsrf(staff),
                new ModerationRequest("PUBLISHED", "Report and safekeeping details are complete."),
                staffBearer).statusCode());
        assertEquals("PUBLISHED", publicationStatus(foundId));

        // A report with missing required text is also rejected server-side.
        OwnedReportResponse lost = createLostReport(
                "Grey scarf", "Grey knitted scarf left in a lecture room.", "Small label on the end.", false);
        long lostId = lost.reportId();
        jdbc.update("UPDATE item_reports SET public_description = '' WHERE report_id = ?", lostId);
        ReportReviewContextResponse incomplete = reviewContext(lostId, staff, staffBearer);
        assertFalse(incomplete.publishAllowed());
        assertTrue(incomplete.blockers().stream().anyMatch(message -> message.contains("public description")));
        HttpResponse<String> blockedLost = patchJson(
                staff,
                "/api/v1/admin/reports/" + lostId + "/moderation",
                fetchCsrf(staff),
                new ModerationRequest("PUBLISHED", "Try publishing an incomplete description."),
                staffBearer);
        assertEquals(409, blockedLost.statusCode(), blockedLost.body());
        jdbc.update(
                "UPDATE item_reports SET public_description = 'Grey knitted scarf left in a lecture room.' WHERE report_id = ?",
                lostId);
        assertEquals(204, patchModeration(lostId, staff, staffBearer).statusCode());
    }

    @Test
    void custodyCanChangeDuringActiveClaimWithoutBreakingClaimHandoverOrAvailabilityRules() throws Exception {
        long reportId = createFoundReport(
                "Blue notebook with spiral binding",
                "Blue A5 notebook with a spiral binding and a red bookmark.",
                "FINDER_HELD",
                null,
                true).reportId();
        ClaimDetailsResponse claim = objectMapper.readValue(
                submitClaim(claimant, reportId, "The notebook has my name written inside the front cover.").body(),
                ClaimDetailsResponse.class);

        // Active claim created while the item is still available: moving it is allowed,
        // but suspending availability is not.
        SafekeepingDetailsResponse availableDetails = getSafekeeping(administrator, reportId);
        HttpResponse<String> pendingTransfer = postCustodyEvent(
                administrator,
                reportId,
                new CustodyEventRequest(
                        CustodyEventType.TRANSFERRED,
                        "DESIGNATED_OFFICE",
                        storageLocationId,
                        administratorId,
                        "Moved from the finder to the campus office while a claim is pending.",
                        LocalDateTime.now(ZoneOffset.UTC)),
                administratorBearer);
        assertEquals(200, pendingTransfer.statusCode(), pendingTransfer.body());
        SafekeepingDetailsResponse afterPendingTransfer = objectMapper.readValue(
                pendingTransfer.body(), SafekeepingDetailsResponse.class);
        assertTrue(afterPendingTransfer.activeClaimExists());
        assertEquals("AVAILABLE", afterPendingTransfer.foundItemStatus());
        assertEquals("Review reporter", afterPendingTransfer.currentCustody().previousCustodianDisplayName());
        assertEquals("FINDER_HELD", afterPendingTransfer.currentCustody().previousArrangementCode());
        assertTrue(availableDetails.currentCustody().previousArrangementId() == null);

        HttpResponse<String> suspendWithActiveClaim = patchJson(
                administrator,
                "/api/v1/admin/found-reports/" + reportId + "/safekeeping/availability",
                fetchCsrf(administrator),
                new FoundAvailabilityRequest(FoundItemStatus.AWAITING_STORAGE, "Try to suspend while claimed."),
                administratorBearer);
        assertEquals(409, suspendWithActiveClaim.statusCode(), suspendWithActiveClaim.body());
        assertTrue(suspendWithActiveClaim.body().contains("ITEM_HAS_ACTIVE_CLAIMS"));

        HttpResponse<String> approved = patchJson(
                administrator,
                "/api/v1/admin/claims/" + claim.claimId() + "/status",
                fetchCsrf(administrator),
                new ClaimDecisionRequest(ClaimStatus.APPROVED, "Notebook description matches the claim."),
                administratorBearer);
        assertEquals(200, approved.statusCode(), approved.body());

        // Original report details stay protected while claim/handover is active.
        HttpResponse<String> ownerEdit = putJson(
                reporter,
                "/api/v1/reports/" + reportId,
                fetchCsrf(reporter),
                new UpdateReportRequest(
                        "Changed title",
                        "Trying to change report details while a claim is active.",
                        categoryId,
                        campusLocationId,
                        "Main Library",
                        LocalDateTime.now(ZoneOffset.UTC).minusHours(1),
                        null,
                        "FINDER_HELD",
                        null,
                        false,
                        false),
                null);
        assertEquals(409, ownerEdit.statusCode(), ownerEdit.body());
        assertTrue(ownerEdit.body().contains("REPORT_HAS_ACTIVE_CLAIM"));

        // A reserved item may still be transferred to another storage location/custodian.
        SafekeepingDetailsResponse reservedDetails = getSafekeeping(administrator, reportId);
        assertEquals("RESERVED_FOR_COLLECTION", reservedDetails.foundItemStatus());
        CustodyEventResponse beforeTransfer = reservedDetails.currentCustody();
        HttpResponse<String> reservedTransfer = postCustodyEvent(
                administrator,
                reportId,
                new CustodyEventRequest(
                        CustodyEventType.TRANSFERRED,
                        "DESIGNATED_OFFICE",
                        storageLocationId,
                        staffId,
                        "Moved to the secure cabinet for collection.",
                        LocalDateTime.now(ZoneOffset.UTC)),
                administratorBearer);
        assertEquals(200, reservedTransfer.statusCode(), reservedTransfer.body());
        SafekeepingDetailsResponse afterReservedTransfer = objectMapper.readValue(
                reservedTransfer.body(), SafekeepingDetailsResponse.class);
        assertEquals("RESERVED_FOR_COLLECTION", afterReservedTransfer.foundItemStatus());
        assertEquals(3, afterReservedTransfer.custodyHistory().size());
        CustodyEventResponse latest = afterReservedTransfer.currentCustody();
        assertEquals(beforeTransfer.arrangementId(), latest.previousArrangementId());
        assertEquals(beforeTransfer.storageLocationId(), latest.previousStorageLocationId());
        assertEquals(beforeTransfer.custodianUserId(), latest.previousCustodianUserId());
        assertEquals(staffId, latest.custodianUserId());
        assertEquals("Review admin", latest.recordedByName());
        assertEquals("Moved to the secure cabinet for collection.", latest.notes());
        assertNotNull(latest.occurredAt());

        // Manual availability changes are blocked for reserved items.
        for (FoundItemStatus target : List.of(FoundItemStatus.AVAILABLE, FoundItemStatus.AWAITING_STORAGE)) {
            HttpResponse<String> manual = patchJson(
                    administrator,
                    "/api/v1/admin/found-reports/" + reportId + "/safekeeping/availability",
                    fetchCsrf(administrator),
                    new FoundAvailabilityRequest(target, "Attempt to override a reserved item."),
                    administratorBearer);
            assertEquals(409, manual.statusCode(), manual.body());
            assertTrue(manual.body().contains("ITEM_STATE_CONTROLLED_BY_CLAIMS_OR_HANDOVER"));
        }

        // The approved claim still schedules and completes its handover normally.
        String handoverScheduledAt = LocalDateTime.now(ZoneOffset.UTC).plusDays(1).withNano(0).toString();
        HttpResponse<String> scheduled = postJson(
                administrator,
                "/api/v1/admin/handovers",
                fetchCsrf(administrator),
                new CreateHandoverRequest(
                        claim.claimId(),
                        LocalDateTime.parse(handoverScheduledAt),
                        "Collect from the Campus Property Desk with photo identification."),
                administratorBearer);
        assertEquals(201, scheduled.statusCode(), scheduled.body());
        HandoverDetailsResponse handover = objectMapper.readValue(scheduled.body(), HandoverDetailsResponse.class);
        HttpResponse<String> completed = patchJson(
                administrator,
                "/api/v1/admin/handovers/" + handover.handoverId() + "/complete",
                fetchCsrf(administrator),
                new CompleteHandoverRequest(
                        LocalDateTime.now(ZoneOffset.UTC),
                        "ID checked and notebook handed to the claimant."),
                administratorBearer);
        assertEquals(200, completed.statusCode(), completed.body());

        SafekeepingDetailsResponse returnedDetails = getSafekeeping(administrator, reportId);
        assertEquals("RETURNED", returnedDetails.foundItemStatus());
        CustodyEventResponse collected = returnedDetails.currentCustody();
        assertEquals("COLLECTED", collected.eventType());
        assertEquals(claimantId, collected.custodianUserId());
        assertEquals(latest.arrangementId(), collected.previousArrangementId());
        assertEquals(latest.storageLocationId(), collected.previousStorageLocationId());
        assertEquals(staffId, collected.previousCustodianUserId());
        assertEquals("Review admin", collected.recordedByName());
        assertEquals("APPROVED", claimContext(claim.claimId(), administrator, administratorBearer).claim().status());

        HttpResponse<String> afterReturn = postCustodyEvent(
                administrator,
                reportId,
                new CustodyEventRequest(
                        CustodyEventType.TRANSFERRED,
                        "DESIGNATED_OFFICE",
                        storageLocationId,
                        administratorId,
                        "Attempt after return.",
                        LocalDateTime.now(ZoneOffset.UTC)),
                administratorBearer);
        assertEquals(409, afterReturn.statusCode(), afterReturn.body());
        assertTrue(afterReturn.body().contains("ITEM_ALREADY_RETURNED"));
    }

    private OwnedReportResponse createLostReport(
            String title,
            String description,
            String privateIdentifiers,
            boolean unknownLocation) throws Exception {
        HttpResponse<String> created = postJson(
                reporter,
                "/api/v1/reports/lost",
                fetchCsrf(reporter),
                new LostReportRequest(
                        title,
                        description,
                        categoryId,
                        unknownLocation ? null : campusLocationId,
                        unknownLocation ? null : "Review Test Campus entrance",
                        LocalDateTime.now(ZoneOffset.UTC).minusHours(2),
                        privateIdentifiers,
                        unknownLocation),
                null);
        assertEquals(201, created.statusCode(), created.body());
        OwnedReportResponse report = objectMapper.readValue(created.body(), OwnedReportResponse.class);
        reportIds.add(report.reportId());
        return report;
    }

    private OwnedReportResponse createFoundReport(
            String title,
            String description,
            String arrangement,
            Long storageId,
            boolean publish) throws Exception {
        HttpResponse<String> created = postJson(
                reporter,
                "/api/v1/reports/found",
                fetchCsrf(reporter),
                new FoundReportRequest(
                        title,
                        description,
                        categoryId,
                        campusLocationId,
                        "Review Test Campus entrance",
                        LocalDateTime.now(ZoneOffset.UTC).minusHours(1),
                        arrangement,
                        storageId,
                        "Private identifying detail for the finder report.",
                        false,
                        false),
                null);
        assertEquals(201, created.statusCode(), created.body());
        OwnedReportResponse report = objectMapper.readValue(created.body(), OwnedReportResponse.class);
        reportIds.add(report.reportId());
        if (publish) {
            HttpResponse<String> published = patchJson(
                    staff,
                    "/api/v1/admin/reports/" + report.reportId() + "/moderation",
                    fetchCsrf(staff),
                    new ModerationRequest("PUBLISHED", "Report details checked."),
                    staffBearer);
            assertEquals(204, published.statusCode(), published.body());
        }
        return report;
    }

    private HttpResponse<String> submitClaim(BrowserSession session, long foundReportId, String details)
            throws Exception {
        String displayName = objectMapper.readTree(get(session, "/api/v1/users/me").body())
                .path("displayName").asText();
        return postJson(
                session,
                "/api/v1/claims",
                fetchCsrf(session),
                new ClaimSubmissionRequest(foundReportId, details, true, displayName),
                null);
    }

    private ReportReviewContextResponse reviewContext(long reportId, BrowserSession session, String bearer)
            throws Exception {
        HttpResponse<String> response = get(session, "/api/v1/admin/reports/" + reportId + "/review-context", bearer);
        assertEquals(200, response.statusCode(), response.body());
        return objectMapper.readValue(response.body(), ReportReviewContextResponse.class);
    }

    private ClaimReviewContextResponse claimContext(long claimId, BrowserSession session, String bearer)
            throws Exception {
        HttpResponse<String> response = get(session, "/api/v1/admin/claims/" + claimId + "/context", bearer);
        assertEquals(200, response.statusCode(), response.body());
        return objectMapper.readValue(response.body(), ClaimReviewContextResponse.class);
    }

    private SafekeepingDetailsResponse getSafekeeping(BrowserSession session, long reportId) throws Exception {
        HttpResponse<String> response = get(
                session, "/api/v1/admin/found-reports/" + reportId + "/safekeeping", administratorBearer);
        assertEquals(200, response.statusCode(), response.body());
        return objectMapper.readValue(response.body(), SafekeepingDetailsResponse.class);
    }

    private HttpResponse<String> patchModeration(long reportId, BrowserSession session, String bearer)
            throws Exception {
        return patchJson(
                session,
                "/api/v1/admin/reports/" + reportId + "/moderation",
                fetchCsrf(session),
                new ModerationRequest("PUBLISHED", "Report details checked."),
                bearer);
    }

    private HttpResponse<String> postCustodyEvent(
            BrowserSession session,
            long reportId,
            CustodyEventRequest request,
            String bearer) throws Exception {
        return postJson(
                session,
                "/api/v1/admin/found-reports/" + reportId + "/safekeeping/events",
                fetchCsrf(session),
                request,
                bearer);
    }

    private void uploadImage(BrowserSession session, long reportId, int index) throws Exception {
        HttpResponse<String> uploaded = postMultipart(
                session,
                "/api/v1/reports/" + reportId + "/images",
                fetchCsrf(session),
                PNG,
                "image/png",
                "evidence-" + index + ".png");
        assertEquals(201, uploaded.statusCode(), uploaded.body());
    }

    private String publicationStatus(long reportId) {
        return jdbc.queryForObject(
                "SELECT publication_status FROM item_reports WHERE report_id = ?",
                String.class,
                reportId);
    }

    private String newEmailFor(String label) {
        return emailPrefix + "-" + label + "@example.test";
    }

    private String newEmail(String label) {
        String email = newEmailFor(label);
        testEmails.add(email);
        return email;
    }

    private long userId(String label) {
        return users.findByEmail(newEmailFor(label)).orElseThrow().userId();
    }

    private BrowserSession registerAndLogin(String label) throws Exception {
        String email = newEmail(label);
        BrowserSession browser = newBrowser();
        HttpResponse<String> registered = postJson(
                browser,
                "/api/v1/auth/register",
                fetchCsrf(browser),
                new RegisterRequest(email, "Review " + label, PASSWORD),
                null);
        assertEquals(201, registered.statusCode(), registered.body());
        return login(email);
    }

    private BrowserSession login(String email) throws Exception {
        BrowserSession browser = newBrowser();
        HttpResponse<String> response = postJson(
                browser,
                "/api/v1/auth/login",
                fetchCsrf(browser),
                new LoginRequest(email, PASSWORD),
                null);
        assertEquals(200, response.statusCode(), response.body());
        return browser;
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

    private HttpResponse<String> get(BrowserSession browser, String path, String bearer) throws Exception {
        return send(browser, "GET", path, null, null, bearer);
    }

    private HttpResponse<byte[]> getBytes(BrowserSession browser, String path, String bearer) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path))
                .header("Accept", "application/octet-stream")
                .GET();
        if (bearer != null) {
            request.header("Authorization", "Bearer " + bearer);
        }
        return browser.client().send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private HttpResponse<String> postJson(
            BrowserSession browser, String path, String csrf, Object body, String bearer) throws Exception {
        return send(browser, "POST", path, csrf, objectMapper.writeValueAsString(body), bearer);
    }

    private HttpResponse<String> putJson(
            BrowserSession browser, String path, String csrf, Object body, String bearer) throws Exception {
        return send(browser, "PUT", path, csrf, objectMapper.writeValueAsString(body), bearer);
    }

    private HttpResponse<String> patchJson(
            BrowserSession browser, String path, String csrf, Object body, String bearer) throws Exception {
        return send(browser, "PATCH", path, csrf, objectMapper.writeValueAsString(body), bearer);
    }

    private HttpResponse<String> postMultipart(
            BrowserSession browser,
            String path,
            String csrf,
            byte[] content,
            String contentType,
            String filename) throws Exception {
        String boundary = "----lostfound-" + UUID.randomUUID();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n"
                + "Content-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(content);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .header("Accept", "application/json")
                .header("X-XSRF-TOKEN", csrf)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build();
        return browser.client().send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> send(
            BrowserSession browser,
            String method,
            String path,
            String csrf,
            String body,
            String bearer) throws Exception {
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
        if (bearer != null) {
            request.header("Authorization", "Bearer " + bearer);
        }
        return browser.client().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }

    private record BrowserSession(HttpClient client, CookieManager cookies) {
    }
}
