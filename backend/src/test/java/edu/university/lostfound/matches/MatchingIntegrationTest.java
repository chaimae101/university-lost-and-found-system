package edu.university.lostfound.matches;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

import edu.university.lostfound.auth.AuthUser;
import edu.university.lostfound.auth.LoginRequest;
import edu.university.lostfound.auth.RegisterRequest;
import edu.university.lostfound.auth.UserRepository;
import edu.university.lostfound.reports.LostReportRequest;
import edu.university.lostfound.reports.ModerationRequest;
import edu.university.lostfound.reports.UpdateReportRequest;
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

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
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
    }

    @AfterEach
    void cleanupMatchingFixtures() {
        jdbc.update(
                "UPDATE system_settings SET setting_value = '45', updated_by = NULL WHERE setting_key = 'matching.minimum_score'");
        jdbc.update(
                "UPDATE system_settings SET setting_value = '75', updated_by = NULL WHERE setting_key = 'matching.strong_score'");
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
                "Blue leather wallet with silver clasp.",
                "private-fact");
        publish(lostId);
        publish(foundId);

        JsonNode potential = objectMapper.readTree(get(lostOwner, "/api/v1/matches?strength=POTENTIAL").body());
        assertEquals(1, potential.path("totalItems").asInt());
        assertEquals("POTENTIAL", potential.path("content").get(0).path("strength").asText());
        assertEquals(70.0, potential.path("content").get(0).path("score").asDouble(), 0.01);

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
        assertEquals(0, objectMapper.readTree(get(otherUser, "/api/v1/matches").body())
                .path("totalItems").asInt());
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
        assertEquals("rules-v2", response.path("algorithmVersion").asText());
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM match_suggestions
                WHERE lost_report_id = ? AND found_report_id = ? AND current_snapshot = TRUE
                """,
                Integer.class,
                lostId,
                foundId));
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

    private void publish(long reportId) throws Exception {
        HttpResponse<String> response = patchJson(
                administrator,
                "/api/v1/admin/reports/" + reportId + "/moderation",
                fetchCsrf(administrator),
                new ModerationRequest("PUBLISHED", "Synthetic matching integration fixture."),
                adminBearer);
        assertEquals(204, response.statusCode(), response.body());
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
