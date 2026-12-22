package edu.university.lostfound.matches;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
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
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;

import edu.university.lostfound.auth.AuthUser;
import edu.university.lostfound.auth.LoginRequest;
import edu.university.lostfound.auth.RegisterRequest;
import edu.university.lostfound.auth.UserRepository;
import edu.university.lostfound.reports.LostReportRequest;
import edu.university.lostfound.reports.ModerationRequest;
import edu.university.lostfound.reports.ReportImageStorage;
import edu.university.lostfound.reports.UpdateReportRequest;
import edu.university.lostfound.security.JwtTokenService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "app.storage.report-image-directory=target/test-matching-report-images")
class MatchingIntegrationTest {

    private static final String PASSWORD = "Matching Integration Password 31!";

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
    private ReportImageStorage imageStorage;

    @Autowired
    private MatchingRecomputeScheduler matchingRecompute;

    private String emailPrefix;
    private final List<String> testEmails = new ArrayList<>();
    private final List<Long> reportIds = new ArrayList<>();
    private BrowserSession lostOwner;
    private BrowserSession foundOwner;
    private BrowserSession otherUser;
    private BrowserSession administrator;
    private long lostOwnerId;
    private long foundOwnerId;
    private long otherUserId;
    private long administratorId;
    private long bagsCategoryId;
    private long keysCategoryId;
    private long electronicsCategoryId;
    private String adminBearer;

    @BeforeEach
    void createActorsAndCategories() throws Exception {
        emailPrefix = "matching-it-" + UUID.randomUUID();
        testEmails.clear();
        reportIds.clear();

        lostOwner = registerAndLogin("lost-owner");
        foundOwner = registerAndLogin("found-owner");
        otherUser = registerAndLogin("other-user");
        lostOwnerId = userId("lost-owner");
        foundOwnerId = userId("found-owner");
        otherUserId = userId("other-user");

        String adminEmail = newEmail("admin");
        administratorId = users.create(
                adminEmail,
                passwordEncoder.encode(PASSWORD),
                "Matching Test Administrator");
        users.assignRole(administratorId, "USER", null);
        users.assignRole(administratorId, "ADMIN", administratorId);
        AuthUser admin = users.findById(administratorId).orElseThrow();
        adminBearer = jwtTokens.issue(admin).value();
        administrator = newBrowser();
        fetchCsrf(administrator);

        bagsCategoryId = categoryId("BAGS");
        keysCategoryId = categoryId("KEYS");
        electronicsCategoryId = categoryId("ELECTRONICS");
    }

    @AfterEach
    void cleanupMatchingFixtures() {
        matchingRecompute.awaitIdle(10_000);
        jdbc.update(
                "UPDATE system_settings SET setting_value = '45', updated_by = NULL WHERE setting_key = 'matching.minimum_score'");
        jdbc.update(
                "UPDATE system_settings SET setting_value = '75', updated_by = NULL WHERE setting_key = 'matching.strong_score'");
        jdbc.update(
                "UPDATE system_settings SET setting_value = '30', updated_by = NULL WHERE setting_key = 'matching.weight.image'");
        for (Long reportId : reportIds) {
            List<Long> suggestionIds = jdbc.queryForList(
                    """
                    SELECT suggestion_id FROM match_suggestions
                    WHERE lost_report_id = ? OR found_report_id = ?
                    """,
                    Long.class,
                    reportId,
                    reportId);
            for (Long suggestionId : suggestionIds) {
                jdbc.update(
                        "DELETE FROM audit_logs WHERE resource_type = 'MATCH_SUGGESTION' AND resource_id = ?",
                        suggestionId);
                jdbc.update("DELETE FROM notifications WHERE suggestion_id = ?", suggestionId);
                jdbc.update("DELETE FROM match_review_history WHERE suggestion_id = ?", suggestionId);
                jdbc.update("DELETE FROM match_factors WHERE suggestion_id = ?", suggestionId);
                jdbc.update("DELETE FROM match_dismissals WHERE suggestion_id = ?", suggestionId);
                jdbc.update("DELETE FROM match_suggestions WHERE suggestion_id = ?", suggestionId);
            }
            jdbc.update(
                    "DELETE FROM audit_logs WHERE resource_type IN ('REPORT', 'MATCHING') AND resource_id = ?",
                    reportId);
            jdbc.update("DELETE FROM notifications WHERE report_id = ?", reportId);
            jdbc.update("DELETE FROM custody_events WHERE found_report_id = ?", reportId);
            jdbc.update("DELETE FROM item_state_history WHERE found_report_id = ?", reportId);
            jdbc.update("DELETE FROM lost_recovery_history WHERE lost_report_id = ?", reportId);
            jdbc.update("DELETE FROM report_status_history WHERE report_id = ?", reportId);
            jdbc.update("DELETE FROM found_report_details WHERE report_id = ?", reportId);
            jdbc.update("DELETE FROM lost_report_details WHERE report_id = ?", reportId);
            List<String> imageKeys = jdbc.queryForList(
                    "SELECT object_key FROM item_images WHERE report_id = ?",
                    String.class,
                    reportId);
            jdbc.update("DELETE FROM item_images WHERE report_id = ?", reportId);
            for (String imageKey : imageKeys) {
                imageStorage.delete(imageKey);
            }
            jdbc.update("DELETE FROM item_reports WHERE report_id = ?", reportId);
        }
        for (String email : testEmails) {
            List<Long> ids = jdbc.queryForList("SELECT user_id FROM users WHERE email = ?", Long.class, email);
            for (Long id : ids) {
                jdbc.update("DELETE FROM audit_logs WHERE actor_id = ?", id);
                jdbc.update("DELETE FROM revoked_tokens WHERE user_id = ?", id);
                jdbc.update("DELETE FROM user_roles WHERE user_id = ? OR assigned_by = ?", id, id);
                jdbc.update("DELETE FROM users WHERE user_id = ?", id);
            }
        }
    }

    @Test
    void usersReceiveOnlyCurrentExplainablePublicMatchesAndAdminsCanReview() throws Exception {
        long lostId = createLost(lostOwner, bagsCategoryId, "Blue leather wallet", "Blue leather wallet with silver clasp.");
        long foundId = createFound(
                foundOwner,
                bagsCategoryId,
                "Blue leather wallet",
                "Blue leather wallet with silver clasp.",
                "PRIVATE_FOUND_STAR_IDENTIFIER");
        publish(lostId);
        publish(foundId);

        HttpResponse<String> userMatches = get(lostOwner, "/api/v1/matches");
        assertEquals(200, userMatches.statusCode(), userMatches.body());
        JsonNode payload = objectMapper.readTree(userMatches.body());
        assertEquals(1, payload.path("totalItems").asInt());
        JsonNode match = payload.path("content").get(0);
        long suggestionId = match.path("suggestionId").asLong();
        assertEquals(lostId, match.path("ownReportId").asLong());
        assertEquals(foundId, match.path("otherReport").path("reportId").asLong());
        assertEquals("STRONG", match.path("strength").asText());
        assertEquals(100.0, match.path("score").asDouble(), 0.01);
        assertFalse(userMatches.body().contains("PRIVATE_FOUND_STAR_IDENTIFIER"));
        assertTrue(match.path("factors").size() >= 5);

        assertEquals(200, get(foundOwner, "/api/v1/matches/" + suggestionId).statusCode());
        assertEquals(404, get(otherUser, "/api/v1/matches/" + suggestionId).statusCode());
        assertEquals(403, get(lostOwner, "/api/v1/admin/matches").statusCode());

        HttpResponse<String> adminQueue = get(
                administrator,
                "/api/v1/admin/matches?reviewStatus=PENDING",
                adminBearer);
        assertEquals(200, adminQueue.statusCode(), adminQueue.body());
        assertTrue(adminQueue.body().contains(Long.toString(suggestionId)));
        HttpResponse<String> adminDetail = get(
                administrator,
                "/api/v1/admin/matches/" + suggestionId,
                adminBearer);
        assertEquals(200, adminDetail.statusCode(), adminDetail.body());
        assertFalse(adminDetail.body().contains("PRIVATE_FOUND_STAR_IDENTIFIER"));
        assertTrue(adminDetail.body().contains("CATEGORY_SAME"));
    }

    @Test
    void userDismissalIsPrivateAndAdminConfirmationOrDismissalIsSeparate() throws Exception {
        long lostId = createLost(lostOwner, bagsCategoryId, "Blue leather wallet", "Blue leather wallet with silver clasp.");
        long foundId = createFound(
                foundOwner,
                bagsCategoryId,
                "Blue leather wallet",
                "Blue leather wallet with silver clasp.",
                "private-fact");
        publish(lostId);
        publish(foundId);
        long suggestionId = firstSuggestion(lostOwner);

        HttpResponse<String> personalDismissal = postJson(
                lostOwner,
                "/api/v1/matches/" + suggestionId + "/dismiss",
                fetchCsrf(lostOwner),
                null,
                null);
        assertEquals(200, personalDismissal.statusCode(), personalDismissal.body());
        assertEquals(0, objectMapper.readTree(get(lostOwner, "/api/v1/matches").body())
                .path("totalItems").asInt());
        assertEquals(404, get(lostOwner, "/api/v1/matches/" + suggestionId).statusCode());
        assertEquals(1, objectMapper.readTree(get(foundOwner, "/api/v1/matches").body())
                .path("totalItems").asInt());

        HttpResponse<String> confirmed = patchJson(
                administrator,
                "/api/v1/admin/matches/" + suggestionId + "/review",
                fetchCsrf(administrator),
                new MatchReviewRequest(MatchReviewStatus.CONFIRMED, "Public report facts are consistent."),
                adminBearer);
        assertEquals(200, confirmed.statusCode(), confirmed.body());
        assertTrue(confirmed.body().contains("\"reviewStatus\":\"CONFIRMED\""));
        assertEquals(1, objectMapper.readTree(get(foundOwner, "/api/v1/matches").body())
                .path("totalItems").asInt());

        long secondLostId = createLost(
                otherUser,
                keysCategoryId,
                "Brass key ring",
                "Three brass keys on a ring with a red tag.");
        long secondFoundId = createFound(
                foundOwner,
                keysCategoryId,
                "Brass key ring",
                "Three brass keys on a ring with a red tag.",
                "private-tag");
        publish(secondLostId);
        publish(secondFoundId);
        long secondSuggestion = firstSuggestion(otherUser);
        HttpResponse<String> dismissed = patchJson(
                administrator,
                "/api/v1/admin/matches/" + secondSuggestion + "/review",
                fetchCsrf(administrator),
                new MatchReviewRequest(MatchReviewStatus.DISMISSED, "The reports describe different objects."),
                adminBearer);
        assertEquals(200, dismissed.statusCode(), dismissed.body());
        assertTrue(dismissed.body().contains("\"reviewStatus\":\"DISMISSED\""));
        assertEquals(404, get(otherUser, "/api/v1/matches/" + secondSuggestion).statusCode());
        assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM match_review_history WHERE suggestion_id IN (?, ?)",
                Integer.class,
                suggestionId,
                secondSuggestion));
    }

    @Test
    void editsCreateAnImmutableCurrentSnapshotAndDoNotDuplicatePairs() throws Exception {
        long lostId = createLost(lostOwner, bagsCategoryId, "Blue leather wallet", "Blue leather wallet with silver clasp.");
        long foundId = createFound(
                foundOwner,
                bagsCategoryId,
                "Blue leather wallet",
                "Blue leather wallet with silver clasp.",
                "private-fact");
        publish(lostId);
        publish(foundId);
        long originalSuggestion = firstSuggestion(lostOwner);

        HttpResponse<String> updated = putJson(
                lostOwner,
                "/api/v1/reports/" + lostId,
                fetchCsrf(lostOwner),
                new UpdateReportRequest(
                        "Blue leather wallet with a brass clasp",
                        "Blue leather wallet with silver clasp and a small stitched corner.",
                        bagsCategoryId,
                        null,
                        "North Library second floor",
                        LocalDateTime.now(ZoneOffset.UTC).minusHours(2),
                        "A private mark inside the fold.",
                        null,
                        null),
                null);
        assertEquals(200, updated.statusCode(), updated.body());
        awaitMatching();
        assertEquals("IN_REVIEW", jdbc.queryForObject(
                "SELECT publication_status FROM item_reports WHERE report_id = ?",
                String.class,
                lostId));
        assertEquals(0, objectMapper.readTree(get(lostOwner, "/api/v1/matches").body())
                .path("totalItems").asInt());
        // Re-approval restores matching with a fresh snapshot and no duplicate current pair.
        publish(lostId);

        long currentSuggestion = firstSuggestion(lostOwner);
        assertTrue(currentSuggestion != originalSuggestion);
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM match_suggestions
                WHERE lost_report_id = ? AND found_report_id = ? AND current_snapshot = TRUE
                """,
                Integer.class,
                lostId,
                foundId));
        assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM match_suggestions WHERE lost_report_id = ? AND found_report_id = ?",
                Integer.class,
                lostId,
                foundId));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM match_suggestions WHERE suggestion_id = ? AND current_snapshot = FALSE",
                Integer.class,
                originalSuggestion));
        assertTrue(get(lostOwner, "/api/v1/reports/" + lostId)
                .body()
                .contains("Blue leather wallet with a brass clasp"));
    }

    @Test
    void onlyEligibleReportsAreMatchedAndAdminThresholdsAreConfigurable() throws Exception {
        long lostId = createLost(
                lostOwner,
                bagsCategoryId,
                "Blue leather wallet",
                "Blue leather wallet with silver clasp.");
        long foundId = createFound(
                foundOwner,
                keysCategoryId,
                "Blue leather wallet",
                "Blue leather wallet with a metal clasp and a small tear.",
                "private-fact");
        publish(lostId);
        publish(foundId);

        JsonNode potential = objectMapper.readTree(get(lostOwner, "/api/v1/matches?strength=POTENTIAL").body());
        assertEquals(1, potential.path("totalItems").asInt());
        assertEquals("POTENTIAL", potential.path("content").get(0).path("strength").asText());
        assertEquals(59.78, potential.path("content").get(0).path("score").asDouble(), 0.01);

        JsonNode settings = objectMapper.readTree(get(
                administrator,
                "/api/v1/admin/matching/settings",
                adminBearer).body());
        assertEquals(45.0, settings.path("minimumScore").asDouble(), 0.01);
        assertEquals(75.0, settings.path("strongScore").asDouble(), 0.01);
        assertEquals(400, putJson(
                administrator,
                "/api/v1/admin/matching/settings",
                fetchCsrf(administrator),
                new MatchingSettingsRequest(
                        new java.math.BigDecimal("80"),
                        new java.math.BigDecimal("70")),
                adminBearer).statusCode());
        assertEquals(200, putJson(
                administrator,
                "/api/v1/admin/matching/settings",
                fetchCsrf(administrator),
                new MatchingSettingsRequest(
                        new java.math.BigDecimal("75"),
                        new java.math.BigDecimal("90")),
                adminBearer).statusCode());
        assertEquals(0, objectMapper.readTree(get(lostOwner, "/api/v1/matches").body())
                .path("totalItems").asInt());

        assertEquals(403, get(otherUser, "/api/v1/admin/matching/settings").statusCode());
        assertEquals(403, putJson(
                otherUser,
                "/api/v1/admin/matching/settings",
                fetchCsrf(otherUser),
                new MatchingSettingsRequest(
                        new java.math.BigDecimal("45"),
                        new java.math.BigDecimal("75")),
                null).statusCode());

        long sameOwnerLost = createLost(
                lostOwner,
                bagsCategoryId,
                "Blue backpack",
                "Blue backpack with a torn side pocket.");
        long sameOwnerFound = createFound(
                lostOwner,
                bagsCategoryId,
                "Blue backpack",
                "Blue backpack with a torn side pocket.",
                "private");
        publish(sameOwnerLost);
        publish(sameOwnerFound);
        assertEquals(0, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM match_suggestions
                WHERE lost_report_id = ? AND found_report_id = ?
                """,
                Integer.class,
                sameOwnerLost,
                sameOwnerFound));

        long unrecoveredLost = createLost(
                otherUser,
                bagsCategoryId,
                "Green canvas bag",
                "Green canvas bag with a small stitched label.");
        long relatedFound = createFound(
                foundOwner,
                bagsCategoryId,
                "Green canvas bag",
                "Green canvas bag with a small stitched label.",
                "private");
        publish(unrecoveredLost);
        publish(relatedFound);
        assertEquals(1, objectMapper.readTree(get(otherUser, "/api/v1/matches").body())
                .path("totalItems").asInt());
        assertEquals(200, postJson(
                otherUser,
                "/api/v1/reports/" + unrecoveredLost + "/recovery",
                fetchCsrf(otherUser),
                new edu.university.lostfound.reports.RecoveryRequest("Owner found the item."),
                null).statusCode());
        awaitMatching();
        assertEquals(0, objectMapper.readTree(get(otherUser, "/api/v1/matches").body())
                .path("totalItems").asInt());
    }

    @Test
    void loweringTheThresholdCreatesNewlyEligibleMatchesAndRaisingItHidesThem() throws Exception {
        assertEquals(200, putJson(
                administrator,
                "/api/v1/admin/matching/settings",
                fetchCsrf(administrator),
                new MatchingSettingsRequest(new java.math.BigDecimal("75"), new java.math.BigDecimal("90")),
                adminBearer).statusCode());
        try {
            long lostId = createLost(
                    lostOwner,
                    bagsCategoryId,
                    "Blue leather wallet",
                    "Blue leather wallet with silver clasp.");
            long foundId = createFound(
                    foundOwner,
                    keysCategoryId,
                    "Blue leather wallet",
                    "Blue leather wallet with a metal clasp and a small tear.",
                    "private-fact");
            publish(lostId);
            publish(foundId);

            assertEquals(0, objectMapper.readTree(get(lostOwner, "/api/v1/matches").body())
                    .path("totalItems").asInt());
            assertEquals(0, currentSuggestionCount(lostId, foundId));

            // The pair scores below 75 but above 55, so lowering the minimum
            // threshold must create and show the suggestion without editing reports.
            assertEquals(200, putJson(
                    administrator,
                    "/api/v1/admin/matching/settings",
                    fetchCsrf(administrator),
                    new MatchingSettingsRequest(new java.math.BigDecimal("55"), new java.math.BigDecimal("90")),
                    adminBearer).statusCode());

            JsonNode afterLowering = objectMapper.readTree(get(lostOwner, "/api/v1/matches").body());
            assertEquals(1, afterLowering.path("totalItems").asInt(), afterLowering.toString());
            assertEquals(59.78, afterLowering.path("content").get(0).path("score").asDouble(), 0.05);
            assertEquals(1, currentSuggestionCount(lostId, foundId));
            long suggestionId = afterLowering.path("content").get(0).path("suggestionId").asLong();
            assertMatchNotifications(suggestionId, lostOwnerId, 1);
            assertMatchNotifications(suggestionId, foundOwnerId, 1);

            assertEquals(200, putJson(
                    administrator,
                    "/api/v1/admin/matching/settings",
                    fetchCsrf(administrator),
                    new MatchingSettingsRequest(new java.math.BigDecimal("75"), new java.math.BigDecimal("90")),
                    adminBearer).statusCode());
            assertEquals(0, objectMapper.readTree(get(lostOwner, "/api/v1/matches").body())
                    .path("totalItems").asInt());
            assertEquals(0, currentSuggestionCount(lostId, foundId));
        } finally {
            jdbc.update(
                    "UPDATE system_settings SET setting_value = '45', updated_by = NULL WHERE setting_key = 'matching.minimum_score'");
            jdbc.update(
                    "UPDATE system_settings SET setting_value = '75', updated_by = NULL WHERE setting_key = 'matching.strong_score'");
        }
    }

    @Test
    void changingFactorWeightsRefreshesStaleScoresBeforeListingMatches() throws Exception {
        long lostId = createLost(
                lostOwner,
                electronicsCategoryId,
                "Black analog wristwatch",
                "Black wristwatch with a silver frame and black leather strap.");
        long foundId = createFound(
                foundOwner,
                electronicsCategoryId,
                "Black analog wristwatch",
                "Black wristwatch with a silver frame and black leather strap.",
                "private-fact");
        byte[] watch = pngBytes(watchPhoto(320, 240, 0.0, 1.0, new Color(236, 231, 222), false));
        uploadPhoto(lostOwner, lostId, watch);
        uploadPhoto(foundOwner, foundId, watch);
        publish(lostId);
        publish(foundId);

        JsonNode before = latestMatch(lostOwner, lostId, foundId);
        long originalSuggestion = before.path("suggestionId").asLong();
        assertEquals(85.0, before.path("score").asDouble(), 0.01);
        assertEquals(15.0, factor(before, "IMAGE").path("contributionPoints").asDouble(), 0.01);

        try {
            jdbc.update(
                    "UPDATE system_settings SET setting_value = '10', updated_by = NULL WHERE setting_key = 'matching.weight.image'");

            // No explicit reconcile call: the next read notices the weight
            // signature changed and recomputes before returning results.
            JsonNode after = latestMatch(lostOwner, lostId, foundId);
            long updatedSuggestion = after.path("suggestionId").asLong();
            double updatedScore = after.path("score").asDouble();
            double updatedImagePoints = factor(after, "IMAGE").path("contributionPoints").asDouble();

            assertTrue(updatedSuggestion != originalSuggestion, "A weight change should create a fresh snapshot.");
            assertTrue(
                    Math.abs(updatedScore - 85.0) > 0.5,
                    "Score should reflect the new image weight: " + updatedScore);
            // 10 image points * 0.5 duplicate cap / 80 total weight * 100 = 6.25
            assertEquals(6.25, updatedImagePoints, 0.01);
            assertEquals(0, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM match_suggestions WHERE suggestion_id = ? AND current_snapshot = TRUE",
                    Integer.class,
                    originalSuggestion));
            assertEquals(1, currentSuggestionCount(lostId, foundId));
        } finally {
            jdbc.update(
                    "UPDATE system_settings SET setting_value = '30', updated_by = NULL WHERE setting_key = 'matching.weight.image'");
        }
    }

    @Test
    void defaultPlaceholderImagesNeverEarnPhotoPointsWhileUploadsDo() throws Exception {
        long lostId = createLost(
                lostOwner,
                electronicsCategoryId,
                "Black analog wristwatch",
                "Black wristwatch with a silver frame and black leather strap.");
        long foundId = createFound(
                foundOwner,
                electronicsCategoryId,
                "Black analog wristwatch",
                "Black wristwatch with a silver frame and black leather strap.",
                "private-fact");

        byte[] watch = pngBytes(watchPhoto(320, 240, 0.0, 1.0, new Color(236, 231, 222), false));
        // Two identical photos stored as DEFAULT placeholders. If they were
        // treated as uploads, visual matching would award about 30 points.
        ReportImageStorage.StoredFile lostPlaceholder = imageStorage.store(
                new MockMultipartFile("file", "lost-default.png", "image/png", watch));
        ReportImageStorage.StoredFile foundPlaceholder = imageStorage.store(
                new MockMultipartFile("file", "found-default.png", "image/png", watch));
        insertDefaultImage(lostId, lostOwnerId, lostPlaceholder);
        insertDefaultImage(foundId, foundOwnerId, foundPlaceholder);

        publish(lostId);
        publish(foundId);

        JsonNode placeholderMatch = latestMatch(lostOwner, lostId, foundId);
        assertEquals(0.0, factor(placeholderMatch, "IMAGE").path("contributionPoints").asDouble(), 0.01);
        assertEquals("IMAGE_NOT_PROVIDED", factor(placeholderMatch, "IMAGE").path("explanationCode").asText());
        // List responses must carry the human-readable explanation for every factor.
        for (JsonNode matchFactor : placeholderMatch.path("factors")) {
            assertFalse(
                    matchFactor.path("explanation").asText().isBlank(),
                    "Missing explanation for " + matchFactor.path("factorCode").asText());
        }
        assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM item_images WHERE report_id IN (?, ?) AND image_origin = 'DEFAULT'",
                Integer.class,
                lostId,
                foundId));

        // Genuine user uploads of the same item from another angle do count.
        uploadPhoto(lostOwner, lostId, watch);
        byte[] secondWatch = pngBytes(watchPhoto(320, 240, 14.0, 0.72, new Color(104, 78, 58), false));
        uploadPhoto(foundOwner, foundId, secondWatch);
        // Genuine uploads on published reports must be re-approved before matching again.
        assertEquals("IN_REVIEW", jdbc.queryForObject(
                "SELECT publication_status FROM item_reports WHERE report_id = ?",
                String.class,
                lostId));
        publish(lostId);
        publish(foundId);

        JsonNode uploadedMatch = latestMatch(lostOwner, lostId, foundId);
        double imagePoints = factor(uploadedMatch, "IMAGE").path("contributionPoints").asDouble();
        assertTrue(imagePoints > 0.0, "A genuine user upload should earn photo points: " + uploadedMatch);
        String imageExplanation = factor(uploadedMatch, "IMAGE").path("explanationCode").asText();
        assertFalse("IMAGE_NOT_PROVIDED".equals(imageExplanation), imageExplanation);
    }

    @Test
    void unrelatedItemsBelowTheThresholdAreNotPersistedOrNotified() throws Exception {
        long otherCategory = categoryId("OTHER");
        long lostId = createLost(
                lostOwner,
                otherCategory,
                "Calculus textbook with handwritten notes",
                "Calculus textbook with a blue cover and handwritten notes in the margins.");
        long foundId = createFound(
                foundOwner,
                otherCategory,
                "Metal water bottle with stickers",
                "Blue metal water bottle covered in travel stickers. Found near the water station.",
                "private-bottle-mark");
        publish(lostId);
        publish(foundId);

        assertEquals(0, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM match_suggestions
                WHERE lost_report_id = ? AND found_report_id = ?
                """,
                Integer.class,
                lostId,
                foundId));
        assertEquals(0, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id IN (?, ?) AND event_type = 'MATCH_SUGGESTED'
                """,
                Integer.class,
                lostOwnerId,
                foundOwnerId));
        assertEquals(0, objectMapper.readTree(get(lostOwner, "/api/v1/matches").body())
                .path("totalItems").asInt());
    }

    @Test
    void characteristicRichTextbookMatchesDespiteBroadCategoryAndWordForms() throws Exception {
        long otherCategory = categoryId("OTHER");
        long documentsCategory = categoryId("DOCUMENTS");
        String description = "Calculus textbook with a blue cover and handwritten notes in the margins.";
        long lostId = createLost(
                lostOwner,
                otherCategory,
                "Calculus textbook with handwritten notes",
                description);
        long foundId = createFound(
                foundOwner,
                documentsCategory,
                "Calculus textbook",
                description,
                "private-name-inside-cover");
        publish(lostId);
        publish(foundId);

        JsonNode matchPage = objectMapper.readTree(get(lostOwner, "/api/v1/matches").body());
        assertEquals(1, matchPage.path("totalItems").asInt());
        JsonNode match = matchPage.path("content").get(0);
        assertEquals("STRONG", match.path("strength").asText());
        assertTrue(match.path("score").asDouble() >= 75.0, match.path("score").asText());
        assertFalse(matchPage.toString().contains("private-name-inside-cover"));
        boolean hasCharacteristics = false;
        boolean hasBroadCategory = false;
        for (JsonNode factor : match.path("factors")) {
            if ("CHARACTERISTICS".equals(factor.path("factorCode").asText())) {
                hasCharacteristics = true;
                assertEquals("CHARACTERISTICS_MATCH", factor.path("explanationCode").asText());
            }
            if ("CATEGORY".equals(factor.path("factorCode").asText())) {
                hasBroadCategory = true;
                assertEquals("CATEGORY_BROAD_MATCH", factor.path("explanationCode").asText());
            }
        }
        assertTrue(hasCharacteristics);
        assertTrue(hasBroadCategory);
        assertEquals(1, objectMapper.readTree(get(foundOwner, "/api/v1/matches").body())
                .path("totalItems").asInt());

        long suggestionId = match.path("suggestionId").asLong();
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND suggestion_id = ? AND event_type = 'MATCH_SUGGESTED'
                """,
                Integer.class,
                lostOwnerId,
                suggestionId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND suggestion_id = ? AND event_type = 'MATCH_SUGGESTED'
                """,
                Integer.class,
                foundOwnerId,
                suggestionId));
    }

    @Test
    void staleSeedStyleFingerprintsDoNotBreakCurrentMatchLists() throws Exception {
        long lostId = createLost(lostOwner, bagsCategoryId, "Blue leather wallet", "Blue leather wallet with silver clasp.");
        long foundId = createFound(
                foundOwner,
                bagsCategoryId,
                "Blue leather wallet",
                "Blue leather wallet with silver clasp.",
                "private-fact");
        publish(lostId);
        publish(foundId);
        long suggestionId = firstSuggestion(lostOwner);

        jdbc.update(
                "UPDATE match_suggestions SET source_fingerprint = ? WHERE suggestion_id = ?",
                "0".repeat(64),
                suggestionId);

        HttpResponse<String> listWithLegacyFingerprint = get(lostOwner, "/api/v1/matches");
        assertEquals(200, listWithLegacyFingerprint.statusCode(), listWithLegacyFingerprint.body());
        assertEquals(1, objectMapper.readTree(listWithLegacyFingerprint.body()).path("totalItems").asInt());
        assertEquals(200, get(lostOwner, "/api/v1/matches/" + suggestionId).statusCode());

        assertEquals(200, postJson(
                lostOwner,
                "/api/v1/reports/" + lostId + "/recovery",
                fetchCsrf(lostOwner),
                new edu.university.lostfound.reports.RecoveryRequest("Owner recovered the item."),
                null).statusCode());
        HttpResponse<String> listAfterRecovery = get(lostOwner, "/api/v1/matches");
        assertEquals(200, listAfterRecovery.statusCode(), listAfterRecovery.body());
        assertEquals(0, objectMapper.readTree(listAfterRecovery.body()).path("totalItems").asInt());
        awaitMatching();
        assertEquals(0, jdbc.queryForObject(
                "SELECT current_snapshot FROM match_suggestions WHERE suggestion_id = ?",
                Integer.class,
                suggestionId));
    }

    @Test
    void publishingMatchingReportsConcurrentlyCreatesOneCurrentSuggestionAndOneNotificationEach()
            throws Exception {
        long lostId = createLost(lostOwner, bagsCategoryId, "Blue leather wallet", "Blue leather wallet with silver clasp.");
        long foundId = createFound(
                foundOwner,
                bagsCategoryId,
                "Blue leather wallet",
                "Blue leather wallet with silver clasp.",
                "private-fact");
        String firstCsrf = fetchCsrf(administrator);
        String secondCsrf = fetchCsrf(administrator);
        CyclicBarrier start = new CyclicBarrier(2);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            Callable<HttpResponse<String>> publishLost = () -> {
                try {
                    start.await(10, TimeUnit.SECONDS);
                } catch (Exception exception) {
                    throw new IllegalStateException("Concurrent publish test failed to synchronize.", exception);
                }
                return patchJson(
                        administrator,
                        "/api/v1/admin/reports/" + lostId + "/moderation",
                        firstCsrf,
                        new ModerationRequest("PUBLISHED", "Concurrent publish fixture."),
                        adminBearer);
            };
            Callable<HttpResponse<String>> publishFound = () -> {
                try {
                    start.await(10, TimeUnit.SECONDS);
                } catch (Exception exception) {
                    throw new IllegalStateException("Concurrent publish test failed to synchronize.", exception);
                }
                return patchJson(
                        administrator,
                        "/api/v1/admin/reports/" + foundId + "/moderation",
                        secondCsrf,
                        new ModerationRequest("PUBLISHED", "Concurrent publish fixture."),
                        adminBearer);
            };
            Future<HttpResponse<String>> lostResult = workers.submit(publishLost);
            Future<HttpResponse<String>> foundResult = workers.submit(publishFound);
            assertEquals(204, lostResult.get(30, TimeUnit.SECONDS).statusCode());
            assertEquals(204, foundResult.get(30, TimeUnit.SECONDS).statusCode());
        } finally {
            workers.shutdownNow();
        }
        awaitMatching();

        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM match_suggestions
                WHERE lost_report_id = ? AND found_report_id = ? AND current_snapshot = TRUE
                """,
                Integer.class,
                lostId,
                foundId));
        long suggestionId = firstSuggestion(lostOwner);
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND suggestion_id = ? AND event_type = 'MATCH_SUGGESTED'
                """,
                Integer.class,
                lostOwnerId,
                suggestionId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND suggestion_id = ? AND event_type = 'MATCH_SUGGESTED'
                """,
                Integer.class,
                foundOwnerId,
                suggestionId));
        assertEquals(1, objectMapper.readTree(get(foundOwner, "/api/v1/matches").body())
                .path("totalItems").asInt());
    }

    @Test
    void foundReportPublishedFirstStillMatchesWhenTheLostReportArrivesLater() throws Exception {
        long foundId = createFound(
                foundOwner,
                bagsCategoryId,
                "Blue leather wallet",
                "Blue leather wallet with silver clasp.",
                "private-fact");
        long lostId = createLost(lostOwner, bagsCategoryId, "Blue leather wallet", "Blue leather wallet with silver clasp.");
        publish(foundId);
        publish(lostId);

        JsonNode matches = objectMapper.readTree(get(foundOwner, "/api/v1/matches").body());
        assertEquals(1, matches.path("totalItems").asInt());
        assertEquals(lostId, matches.path("content").get(0).path("otherReport").path("reportId").asLong());
    }

    @Test
    void administratorCanReconcileLegacySnapshotsOnDemand() throws Exception {
        long lostId = createLost(lostOwner, bagsCategoryId, "Blue leather wallet", "Blue leather wallet with silver clasp.");
        long foundId = createFound(
                foundOwner,
                bagsCategoryId,
                "Blue leather wallet",
                "Blue leather wallet with silver clasp.",
                "private-fact");
        publish(lostId);
        publish(foundId);
        long originalSuggestion = firstSuggestion(lostOwner);
        jdbc.update("UPDATE match_suggestions SET current_snapshot = FALSE WHERE suggestion_id = ?", originalSuggestion);

        assertEquals(403, postJson(
                otherUser,
                "/api/v1/admin/matching/settings/reconcile",
                fetchCsrf(otherUser),
                null,
                null).statusCode());
        HttpResponse<String> reconciled = postJson(
                administrator,
                "/api/v1/admin/matching/settings/reconcile",
                fetchCsrf(administrator),
                null,
                adminBearer);
        assertEquals(200, reconciled.statusCode(), reconciled.body());
        JsonNode response = objectMapper.readTree(reconciled.body());
        assertTrue(response.path("reportsRecomputed").asInt() >= 2);
        assertEquals("rules-v3", response.path("algorithmVersion").asText());
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM match_suggestions
                WHERE lost_report_id = ? AND found_report_id = ? AND current_snapshot = TRUE
                """,
                Integer.class,
                lostId,
                foundId));
    }

    @Test
    void photosUploadedBeforePublishingAreComparedAndExplainedInBothDirections() throws Exception {
        long lostId = createLost(
                lostOwner,
                electronicsCategoryId,
                "Black analog wristwatch",
                "Black wristwatch with a silver frame and black leather strap.");
        long foundId = createFound(
                foundOwner,
                electronicsCategoryId,
                "Black analog wristwatch",
                "Black wristwatch with a silver frame and black leather strap.",
                "private-fact");
        byte[] watch = pngBytes(watchPhoto(320, 240, 0.0, 1.0, new Color(236, 231, 222), false));
        assertTrue(uploadPhoto(lostOwner, lostId, watch) > 0);
        assertTrue(uploadPhoto(foundOwner, foundId, watch) > 0);
        publish(lostId);
        publish(foundId);

        JsonNode lostMatches = objectMapper.readTree(get(lostOwner, "/api/v1/matches").body());
        assertEquals(1, lostMatches.path("totalItems").asInt(), lostMatches.toString());
        JsonNode lostMatch = lostMatches.path("content").get(0);
        long suggestionId = lostMatch.path("suggestionId").asLong();
        assertEquals(lostId, lostMatch.path("ownReportId").asLong());
        assertEquals(foundId, lostMatch.path("otherReport").path("reportId").asLong());
        assertEquals(85.0, lostMatch.path("score").asDouble(), 0.01);
        assertEquals("STRONG", lostMatch.path("strength").asText());
        assertEquals(15.0, factor(lostMatch, "IMAGE").path("contributionPoints").asDouble(), 0.01);
        assertEquals("IMAGE_DUPLICATE_UPLOAD", factor(lostMatch, "IMAGE").path("explanationCode").asText());
        assertEquals(7, lostMatch.path("factors").size());

        JsonNode foundMatches = objectMapper.readTree(get(foundOwner, "/api/v1/matches").body());
        assertEquals(1, foundMatches.path("totalItems").asInt(), foundMatches.toString());
        JsonNode foundMatch = foundMatches.path("content").get(0);
        assertEquals(suggestionId, foundMatch.path("suggestionId").asLong());
        assertEquals(foundId, foundMatch.path("ownReportId").asLong());
        assertEquals(lostId, foundMatch.path("otherReport").path("reportId").asLong());
        assertEquals(85.0, foundMatch.path("score").asDouble(), 0.01);
        assertEquals(15.0, factor(foundMatch, "IMAGE").path("contributionPoints").asDouble(), 0.01);
        assertEquals("IMAGE_DUPLICATE_UPLOAD", factor(foundMatch, "IMAGE").path("explanationCode").asText());

        assertEquals(1, currentSuggestionCount(lostId, foundId));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM match_suggestions WHERE lost_report_id = ? AND found_report_id = ?",
                Integer.class,
                lostId,
                foundId));
        assertMatchNotifications(suggestionId, lostOwnerId, 1);
        assertMatchNotifications(suggestionId, foundOwnerId, 1);
    }

    @Test
    void uploadingReplacingAndDeletingPhotosRecomputesScoresWithoutDuplicateCurrentMatches() throws Exception {
        long lostId = createLost(
                lostOwner,
                electronicsCategoryId,
                "Black analog wristwatch",
                "Black wristwatch with a silver frame and black leather strap.");
        long foundId = createFound(
                foundOwner,
                electronicsCategoryId,
                "Black analog wristwatch",
                "Black wristwatch with a silver frame and black leather strap.",
                "private-fact");
        publish(lostId);
        publish(foundId);

        JsonNode withoutPhotos = latestMatch(lostOwner, lostId, foundId);
        long withoutPhotosSuggestion = withoutPhotos.path("suggestionId").asLong();
        assertEquals(100.0, withoutPhotos.path("score").asDouble(), 0.01);
        assertEquals(0.0, factor(withoutPhotos, "IMAGE").path("contributionPoints").asDouble(), 0.01);
        assertEquals("IMAGE_NOT_PROVIDED", factor(withoutPhotos, "IMAGE").path("explanationCode").asText());
        assertEquals(1, currentSuggestionCount(lostId, foundId));

        byte[] watch = pngBytes(watchPhoto(320, 240, 0.0, 1.0, new Color(236, 231, 222), false));
        uploadPhoto(lostOwner, lostId, watch);
        assertEquals("IN_REVIEW", jdbc.queryForObject(
                "SELECT publication_status FROM item_reports WHERE report_id = ?",
                String.class,
                lostId));
        publish(lostId);

        JsonNode onlyLostHasPhoto = latestMatch(lostOwner, lostId, foundId);
        long onlyLostPhotoSuggestion = onlyLostHasPhoto.path("suggestionId").asLong();
        assertTrue(onlyLostPhotoSuggestion != withoutPhotosSuggestion);
        assertEquals(100.0, onlyLostHasPhoto.path("score").asDouble(), 0.01);
        assertEquals(0.0, factor(onlyLostHasPhoto, "IMAGE").path("contributionPoints").asDouble(), 0.01);
        assertEquals("IMAGE_NOT_PROVIDED", factor(onlyLostHasPhoto, "IMAGE").path("explanationCode").asText());
        assertEquals(1, currentSuggestionCount(lostId, foundId));

        byte[] bottle = pngBytes(waterBottlePhoto(320, 240));
        uploadPhoto(foundOwner, foundId, bottle);
        publish(foundId);
        JsonNode bottleMatch = latestMatch(lostOwner, lostId, foundId);
        double bottleScore = bottleMatch.path("score").asDouble();
        double bottleImagePoints = factor(bottleMatch, "IMAGE").path("contributionPoints").asDouble();
        String bottleExplanation = factor(bottleMatch, "IMAGE").path("explanationCode").asText();
        assertTrue(bottleScore >= 70.0 && bottleScore < 100.0, "Unexpected score with an unrelated photo: " + bottleScore);
        assertTrue(bottleImagePoints > 0.0 && bottleImagePoints < 15.0, "Unexpected image points: " + bottleImagePoints);
        assertTrue(
                "IMAGE_LOW_SIMILARITY".equals(bottleExplanation) || "IMAGE_SOME_SIMILARITY".equals(bottleExplanation),
                "Unexpected image explanation: " + bottleExplanation);
        assertEquals(1, currentSuggestionCount(lostId, foundId));

        byte[] secondWatch = pngBytes(watchPhoto(320, 240, 14.0, 0.72, new Color(104, 78, 58), false));
        long secondWatchId = uploadPhoto(foundOwner, foundId, secondWatch);
        publish(foundId);
        JsonNode bestPairMatch = latestMatch(lostOwner, lostId, foundId);
        double bestPairScore = bestPairMatch.path("score").asDouble();
        double bestPairImagePoints = factor(bestPairMatch, "IMAGE").path("contributionPoints").asDouble();
        assertTrue(bestPairScore > bottleScore, "A second watch photo should beat the bottle: " + bestPairScore);
        assertTrue(bestPairImagePoints > bottleImagePoints, "Best-pair matching should pick the watch photo.");
        assertTrue(bestPairImagePoints < 30.0, "Different photos should not score as identical.");
        assertEquals(1, currentSuggestionCount(lostId, foundId));
        JsonNode foundSide = latestMatch(foundOwner, foundId, lostId);
        assertEquals(bestPairMatch.path("suggestionId").asLong(), foundSide.path("suggestionId").asLong());
        assertEquals(bestPairScore, foundSide.path("score").asDouble(), 0.01);

        long bottleImageId = jdbc.queryForObject(
                """
                SELECT image_id FROM item_images
                WHERE report_id = ? AND media_type = 'image/png'
                ORDER BY image_id ASC LIMIT 1
                """,
                Long.class,
                foundId);
        deletePhoto(foundOwner, foundId, bottleImageId);
        publish(foundId);
        JsonNode afterBottleDelete = latestMatch(lostOwner, lostId, foundId);
        assertEquals(bestPairScore, afterBottleDelete.path("score").asDouble(), 0.01);
        assertEquals(1, currentSuggestionCount(lostId, foundId));

        deletePhoto(foundOwner, foundId, secondWatchId);
        publish(foundId);
        JsonNode afterAllDeletes = latestMatch(lostOwner, lostId, foundId);
        assertEquals(100.0, afterAllDeletes.path("score").asDouble(), 0.01);
        assertEquals(0.0, factor(afterAllDeletes, "IMAGE").path("contributionPoints").asDouble(), 0.01);
        assertEquals("IMAGE_NOT_PROVIDED", factor(afterAllDeletes, "IMAGE").path("explanationCode").asText());
        assertEquals(1, currentSuggestionCount(lostId, foundId));
        assertEquals(1, objectMapper.readTree(get(lostOwner, "/api/v1/matches").body())
                .path("totalItems").asInt());
        assertEquals(1, objectMapper.readTree(get(foundOwner, "/api/v1/matches").body())
                .path("totalItems").asInt());
    }

    @Test
    void foundReportWithPhotoPublishedFirstMatchesWhenTheLostPhotoArrivesLater() throws Exception {
        long foundId = createFound(
                foundOwner,
                electronicsCategoryId,
                "Black analog wristwatch",
                "Black wristwatch with a silver frame and black leather strap.",
                "private-fact");
        byte[] watch = pngBytes(watchPhoto(320, 240, 0.0, 1.0, new Color(236, 231, 222), false));
        uploadPhoto(foundOwner, foundId, watch);
        publish(foundId);

        long lostId = createLost(
                lostOwner,
                electronicsCategoryId,
                "Black analog wristwatch",
                "Black wristwatch with a silver frame and black leather strap.");
        uploadPhoto(lostOwner, lostId, watch);
        publish(lostId);

        JsonNode foundMatches = objectMapper.readTree(get(foundOwner, "/api/v1/matches").body());
        assertEquals(1, foundMatches.path("totalItems").asInt(), foundMatches.toString());
        JsonNode foundMatch = foundMatches.path("content").get(0);
        long suggestionId = foundMatch.path("suggestionId").asLong();
        assertEquals(foundId, foundMatch.path("ownReportId").asLong());
        assertEquals(lostId, foundMatch.path("otherReport").path("reportId").asLong());
        assertEquals(85.0, foundMatch.path("score").asDouble(), 0.01);
        assertEquals(15.0, factor(foundMatch, "IMAGE").path("contributionPoints").asDouble(), 0.01);
        assertEquals("IMAGE_DUPLICATE_UPLOAD", factor(foundMatch, "IMAGE").path("explanationCode").asText());

        JsonNode lostMatches = objectMapper.readTree(get(lostOwner, "/api/v1/matches").body());
        assertEquals(1, lostMatches.path("totalItems").asInt(), lostMatches.toString());
        JsonNode lostMatch = lostMatches.path("content").get(0);
        assertEquals(suggestionId, lostMatch.path("suggestionId").asLong());
        assertEquals(lostId, lostMatch.path("ownReportId").asLong());
        assertEquals(foundId, lostMatch.path("otherReport").path("reportId").asLong());
        assertEquals(1, currentSuggestionCount(lostId, foundId));
    }

    @Test
    void unrelatedPhotoLowersTheVisualScoreButKeepsTheTextMatch() throws Exception {
        long lostId = createLost(
                lostOwner,
                electronicsCategoryId,
                "Black analog wristwatch",
                "Black wristwatch with a silver frame and black leather strap.");
        long foundId = createFound(
                foundOwner,
                electronicsCategoryId,
                "Black analog wristwatch",
                "Black wristwatch with a silver frame and black leather strap.",
                "private-fact");
        uploadPhoto(lostOwner, lostId, pngBytes(watchPhoto(320, 240, 0.0, 1.0, new Color(236, 231, 222), false)));
        uploadPhoto(foundOwner, foundId, pngBytes(waterBottlePhoto(320, 240)));
        publish(lostId);
        publish(foundId);

        JsonNode matches = objectMapper.readTree(get(lostOwner, "/api/v1/matches").body());
        assertEquals(1, matches.path("totalItems").asInt(), matches.toString());
        JsonNode match = matches.path("content").get(0);
        double score = match.path("score").asDouble();
        double imagePoints = factor(match, "IMAGE").path("contributionPoints").asDouble();
        assertTrue(score >= 70.0 && score < 100.0, "The text match should stay visible: " + score);
        assertTrue(imagePoints < 15.0, "The unrelated photo should not earn a high image score.");
        assertEquals(15.0, factor(match, "CATEGORY").path("contributionPoints").asDouble(), 0.01);
        assertEquals(15.0, factor(match, "NAME").path("contributionPoints").asDouble(), 0.01);
        assertEquals(15.0, factor(match, "DESCRIPTION").path("contributionPoints").asDouble(), 0.01);
        assertEquals(15.0, factor(match, "CHARACTERISTICS").path("contributionPoints").asDouble(), 0.01);
    }

    private long createLost(BrowserSession owner, long categoryId, String title, String description)
            throws Exception {
        HttpResponse<String> response = postJson(
                owner,
                "/api/v1/reports/lost",
                fetchCsrf(owner),
                new LostReportRequest(
                        title,
                        description,
                        categoryId,
                        null,
                        "North Library second floor",
                        LocalDateTime.now(ZoneOffset.UTC).minusHours(3),
                        "PRIVATE_LOST_IDENTIFIER"),
                null);
        assertEquals(201, response.statusCode(), response.body());
        long reportId = objectMapper.readTree(response.body()).path("reportId").asLong();
        reportIds.add(reportId);
        return reportId;
    }

    private long createFound(
            BrowserSession owner,
            long categoryId,
            String title,
            String description,
            String privateIdentifiers) throws Exception {
        HttpResponse<String> response = postJson(
                owner,
                "/api/v1/reports/found",
                fetchCsrf(owner),
                new edu.university.lostfound.reports.FoundReportRequest(
                        title,
                        description,
                        categoryId,
                        null,
                        "North Library second floor",
                        LocalDateTime.now(ZoneOffset.UTC).minusHours(2),
                        "FINDER_HELD",
                        null,
                        privateIdentifiers),
                null);
        assertEquals(201, response.statusCode(), response.body());
        long reportId = objectMapper.readTree(response.body()).path("reportId").asLong();
        reportIds.add(reportId);
        return reportId;
    }

    private void awaitMatching() {
        assertTrue(
                matchingRecompute.awaitIdle(15_000),
                "Matching recomputation did not finish in time.");
    }

    private void insertDefaultImage(long reportId, long uploadedBy, ReportImageStorage.StoredFile file) {
        jdbc.update(
                """
                INSERT INTO item_images
                    (report_id, uploaded_by, image_origin, object_key, media_type,
                     size_bytes, sha256_hex, alt_text)
                VALUES (?, ?, 'DEFAULT', ?, ?, ?, ?, NULL)
                """,
                reportId,
                uploadedBy,
                file.objectKey(),
                file.mediaType(),
                file.sizeBytes(),
                file.sha256Hex());
    }

    private void publish(long reportId) throws Exception {
        HttpResponse<String> response = patchJson(
                administrator,
                "/api/v1/admin/reports/" + reportId + "/moderation",
                fetchCsrf(administrator),
                new ModerationRequest("PUBLISHED", "Synthetic matching integration fixture."),
                adminBearer);
        assertEquals(204, response.statusCode(), response.body());
        awaitMatching();
    }

    private long firstSuggestion(BrowserSession owner) throws Exception {
        JsonNode json = objectMapper.readTree(get(owner, "/api/v1/matches").body());
        assertTrue(json.path("content").size() > 0, json.toString());
        return json.path("content").get(0).path("suggestionId").asLong();
    }

    private long categoryId(String code) {
        return jdbc.queryForObject(
                "SELECT category_id FROM categories WHERE category_code = ?",
                Long.class,
                code);
    }

    private long uploadPhoto(BrowserSession owner, long reportId, byte[] png) throws Exception {
        HttpResponse<String> response = postMultipart(
                owner,
                "/api/v1/reports/" + reportId + "/images",
                fetchCsrf(owner),
                png,
                "image/png",
                "photo-" + UUID.randomUUID() + ".png");
        assertEquals(201, response.statusCode(), response.body());
        awaitMatching();
        return objectMapper.readTree(response.body()).path("imageId").asLong();
    }

    private void deletePhoto(BrowserSession owner, long reportId, long imageId) throws Exception {
        HttpResponse<String> response = send(
                owner,
                "DELETE",
                "/api/v1/reports/" + reportId + "/images/" + imageId,
                fetchCsrf(owner),
                null,
                null);
        assertEquals(204, response.statusCode(), response.body());
        awaitMatching();
    }

    private HttpResponse<String> postMultipart(
            BrowserSession browser,
            String path,
            String csrf,
            byte[] content,
            String contentType,
            String filename) throws Exception {
        String boundary = "----lostfound-" + UUID.randomUUID();
        byte[] prefix = ("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n"
                + "Content-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8);
        byte[] suffix = ("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(prefix);
        body.write(content);
        body.write(suffix);
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .header("Accept", "application/json")
                .header("X-XSRF-TOKEN", csrf)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build();
        return browser.client().send(request, HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode latestMatch(BrowserSession owner, long ownReportId, long otherReportId) throws Exception {
        JsonNode matches = objectMapper.readTree(get(owner, "/api/v1/matches").body());
        for (JsonNode match : matches.path("content")) {
            if (match.path("ownReportId").asLong() == ownReportId
                    && match.path("otherReport").path("reportId").asLong() == otherReportId) {
                return match;
            }
        }
        throw new AssertionError(
                "No current match for report " + ownReportId + " and report " + otherReportId + ": " + matches);
    }

    private JsonNode factor(JsonNode match, String factorCode) {
        for (JsonNode factor : match.path("factors")) {
            if (factorCode.equals(factor.path("factorCode").asText())) {
                return factor;
            }
        }
        throw new AssertionError("Match did not include the " + factorCode + " factor: " + match);
    }

    private int currentSuggestionCount(long lostId, long foundId) {
        return jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM match_suggestions
                WHERE lost_report_id = ? AND found_report_id = ? AND current_snapshot = TRUE
                """,
                Integer.class,
                lostId,
                foundId);
    }

    private void assertMatchNotifications(long suggestionId, long recipientId, int expected) {
        assertEquals(expected, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE recipient_id = ? AND suggestion_id = ? AND event_type = 'MATCH_SUGGESTED'
                """,
                Integer.class,
                recipientId,
                suggestionId));
    }

    private byte[] pngBytes(BufferedImage image) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", output));
        return output.toByteArray();
    }

    private BufferedImage watchPhoto(
            int width,
            int height,
            double rotationDegrees,
            double brightness,
            Color background,
            boolean brownStrap) {
        Color caseColor = brownStrap ? new Color(150, 92, 48) : new Color(188, 190, 198);
        Color strapColor = brownStrap ? new Color(66, 44, 32) : new Color(32, 31, 38);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.setColor(scale(background, brightness));
            graphics.fillRect(0, 0, width, height);

            AffineTransform originalTransform = graphics.getTransform();
            graphics.translate(width / 2.0, height / 2.0);
            graphics.rotate(Math.toRadians(rotationDegrees));
            double scale = rotationDegrees == 0.0 ? 1.0 : 0.88;
            graphics.scale(scale, scale);
            graphics.translate(-width / 2.0, -height / 2.0);

            int centerX = width / 2;
            int centerY = height / 2;
            int strapWidth = (int) (width * 0.13);
            int strapTop = (int) (height * 0.04);
            int strapBottom = (int) (height * 0.96);
            graphics.setColor(scale(strapColor, brightness));
            graphics.fillRoundRect(
                    centerX - strapWidth / 2,
                    strapTop,
                    strapWidth,
                    strapBottom - strapTop,
                    strapWidth / 2,
                    strapWidth / 2);
            graphics.setColor(scale(blend(strapColor, Color.WHITE, 0.25), brightness));
            for (int notch = strapTop + 14; notch < strapBottom - 14; notch += 13) {
                graphics.fillRect(centerX - strapWidth / 2 + 4, notch, strapWidth - 8, 2);
            }

            int caseSize = (int) (Math.min(width, height) * 0.52);
            int caseX = centerX - caseSize / 2;
            int caseY = centerY - caseSize / 2;
            graphics.setColor(scale(caseColor, brightness));
            graphics.fillOval(caseX, caseY, caseSize, caseSize);
            graphics.setColor(scale(blend(caseColor, Color.BLACK, 0.30), brightness));
            graphics.setStroke(new BasicStroke(Math.max(2f, caseSize * 0.045f)));
            graphics.drawOval(caseX + 3, caseY + 3, caseSize - 6, caseSize - 6);

            int dialInset = (int) (caseSize * 0.12);
            int dialSize = caseSize - dialInset * 2;
            graphics.setColor(scale(new Color(16, 24, 38), brightness));
            graphics.fillOval(caseX + dialInset, caseY + dialInset, dialSize, dialSize);

            graphics.setColor(scale(new Color(236, 236, 240), brightness));
            graphics.setStroke(new BasicStroke(Math.max(1.5f, caseSize * 0.025f)));
            for (int tick = 0; tick < 12; tick++) {
                double angle = Math.toRadians(tick * 30.0);
                int outer = (int) (dialSize * 0.42);
                int inner = (int) (dialSize * 0.34);
                int tickX1 = centerX + (int) (Math.sin(angle) * inner);
                int tickY1 = centerY - (int) (Math.cos(angle) * inner);
                int tickX2 = centerX + (int) (Math.sin(angle) * outer);
                int tickY2 = centerY - (int) (Math.cos(angle) * outer);
                graphics.drawLine(tickX1, tickY1, tickX2, tickY2);
            }
            graphics.setStroke(new BasicStroke(
                    Math.max(2f, caseSize * 0.035f),
                    BasicStroke.CAP_ROUND,
                    BasicStroke.JOIN_ROUND));
            graphics.drawLine(centerX, centerY, centerX - (int) (dialSize * 0.04), centerY - (int) (dialSize * 0.26));
            graphics.drawLine(centerX, centerY, centerX + (int) (dialSize * 0.20), centerY + (int) (dialSize * 0.10));
            graphics.setColor(scale(new Color(196, 62, 58), brightness));
            graphics.setStroke(new BasicStroke(Math.max(1.5f, caseSize * 0.018f)));
            graphics.drawLine(centerX, centerY, centerX + (int) (dialSize * 0.12), centerY - (int) (dialSize * 0.30));
            graphics.setColor(scale(new Color(210, 212, 220), brightness));
            graphics.fillOval(centerX - 3, centerY - 3, 6, 6);
            graphics.setTransform(originalTransform);
        } finally {
            graphics.dispose();
        }
        return image;
    }

    private BufferedImage waterBottlePhoto(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(new Color(242, 239, 232));
            graphics.fillRect(0, 0, width, height);
            int bottleWidth = (int) (width * 0.30);
            int bottleHeight = (int) (height * 0.68);
            int bottleX = width / 2 - bottleWidth / 2;
            int bottleY = height / 2 - bottleHeight / 2 + 12;
            graphics.setColor(new Color(46, 108, 186));
            graphics.fillRoundRect(bottleX, bottleY, bottleWidth, bottleHeight, bottleWidth / 3, bottleWidth / 3);
            graphics.setColor(new Color(188, 196, 204));
            graphics.fillRoundRect(
                    bottleX + bottleWidth / 4,
                    bottleY - (int) (height * 0.12),
                    bottleWidth / 2,
                    (int) (height * 0.14),
                    10,
                    10);
            graphics.setColor(new Color(238, 238, 232));
            graphics.fillRect(
                    bottleX + 6,
                    bottleY + (int) (bottleHeight * 0.35),
                    bottleWidth - 12,
                    (int) (bottleHeight * 0.22));
            graphics.setColor(new Color(60, 92, 130));
            graphics.setStroke(new BasicStroke(2f));
            for (int line = 0; line < 3; line++) {
                graphics.drawLine(
                        bottleX + 12,
                        bottleY + (int) (bottleHeight * 0.40) + line * 8,
                        bottleX + bottleWidth - 12,
                        bottleY + (int) (bottleHeight * 0.40) + line * 8);
            }
        } finally {
            graphics.dispose();
        }
        return image;
    }

    private Color blend(Color first, Color second, double secondShare) {
        double firstShare = 1.0 - secondShare;
        return new Color(
                clamp((int) Math.round(first.getRed() * firstShare + second.getRed() * secondShare)),
                clamp((int) Math.round(first.getGreen() * firstShare + second.getGreen() * secondShare)),
                clamp((int) Math.round(first.getBlue() * firstShare + second.getBlue() * secondShare)));
    }

    private Color scale(Color color, double brightness) {
        return new Color(
                clamp((int) Math.round(color.getRed() * brightness)),
                clamp((int) Math.round(color.getGreen() * brightness)),
                clamp((int) Math.round(color.getBlue() * brightness)));
    }

    private int clamp(int value) {
        return Math.max(0, Math.min(255, value));
    }

    private BrowserSession registerAndLogin(String label) throws Exception {
        String email = newEmail(label);
        BrowserSession browser = newBrowser();
        HttpResponse<String> registered = postJson(
                browser,
                "/api/v1/auth/register",
                fetchCsrf(browser),
                new RegisterRequest(email, "Matching " + label, PASSWORD),
                null);
        assertEquals(201, registered.statusCode(), registered.body());
        assertEquals(200, postJson(
                browser,
                "/api/v1/auth/login",
                fetchCsrf(browser),
                new LoginRequest(email, PASSWORD),
                null).statusCode());
        return browser;
    }

    private long userId(String label) {
        return users.findByEmail(emailPrefix + "-" + label + "@example.test")
                .orElseThrow()
                .userId();
    }

    private String newEmail(String label) {
        String email = emailPrefix + "-" + label + "@example.test";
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

    private HttpResponse<String> postJson(
            BrowserSession browser,
            String path,
            String csrf,
            Object body,
            String bearerToken) throws Exception {
        return send(browser, "POST", path, csrf, body == null ? null : objectMapper.writeValueAsString(body), bearerToken);
    }

    private HttpResponse<String> putJson(
            BrowserSession browser,
            String path,
            String csrf,
            Object body,
            String bearerToken) throws Exception {
        return send(browser, "PUT", path, csrf, objectMapper.writeValueAsString(body), bearerToken);
    }

    private HttpResponse<String> patchJson(
            BrowserSession browser,
            String path,
            String csrf,
            Object body,
            String bearerToken) throws Exception {
        return send(browser, "PATCH", path, csrf, objectMapper.writeValueAsString(body), bearerToken);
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
