package edu.university.lostfound.reports;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import edu.university.lostfound.auth.AuthUserResponse;
import edu.university.lostfound.auth.LoginRequest;
import edu.university.lostfound.auth.RegisterRequest;
import edu.university.lostfound.auth.UserRepository;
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

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "app.storage.report-image-directory=target/test-report-images",
            "app.reports.expiry-check-initial-delay-ms=3600000"
        })
class ReportIntegrationTest {

    private static final String TEST_PASSWORD = "Report Test Password 62!";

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
    private ReportExpiryService reportExpiryService;

    private String emailPrefix;
    private final List<String> testEmails = new ArrayList<>();
    private BrowserSession reporter;
    private BrowserSession admin;
    private String adminBearer;
    private long categoryOther;
    private long categoryKeys;
    private long campusLocationId;
    private long storageLocationId;
    private final List<Long> createdCategoryIds = new ArrayList<>();
    private final List<Long> createdCampusLocationIds = new ArrayList<>();
    private final List<Long> createdStorageLocationIds = new ArrayList<>();
    private long adminId;

    @BeforeEach
    void createReportActorsAndLocations() throws Exception {
        emailPrefix = "report-it-" + UUID.randomUUID();
        testEmails.clear();

        String reporterEmail = newEmail("reporter");
        reporter = newBrowser();
        String csrf = fetchCsrf(reporter);
        assertEquals(201, postJson(
                reporter,
                "/api/v1/auth/register",
                csrf,
                new RegisterRequest(reporterEmail, "Report Test User", TEST_PASSWORD),
                null).statusCode());
        csrf = fetchCsrf(reporter);
        assertEquals(200, postJson(
                reporter,
                "/api/v1/auth/login",
                csrf,
                new LoginRequest(reporterEmail, TEST_PASSWORD),
                null).statusCode());

        String adminEmail = newEmail("moderator");
        adminId = users.create(
                adminEmail,
                passwordEncoder.encode(TEST_PASSWORD),
                "Report Test Moderator");
        users.assignRole(adminId, "USER", null);
        users.assignRole(adminId, "ADMIN", adminId);
        AuthUser adminAccount = users.findById(adminId).orElseThrow();
        adminBearer = jwtTokens.issue(adminAccount).value();
        admin = newBrowser();
        fetchCsrf(admin);

        categoryOther = jdbc.queryForObject(
                "SELECT category_id FROM categories WHERE category_code = 'OTHER'",
                Long.class);
        categoryKeys = jdbc.queryForObject(
                "SELECT category_id FROM categories WHERE category_code = 'KEYS'",
                Long.class);

        String suffix = UUID.randomUUID().toString();
        jdbc.update(
                "INSERT INTO campus_locations (location_code, display_name) VALUES (?, ?)",
                "REPORT-TEST-" + suffix,
                "Report Test Campus Area");
        campusLocationId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update(
                """
                INSERT INTO storage_locations (location_code, display_name, campus_location_id)
                VALUES (?, ?, ?)
                """,
                "REPORT-TEST-STORAGE-" + suffix,
                "Report Test Collection Point",
                campusLocationId);
        storageLocationId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    @AfterEach
    void removeReportFixtures() {
        for (String email : testEmails) {
            List<Long> userIds = jdbc.queryForList(
                    "SELECT user_id FROM users WHERE email = ?",
                    Long.class,
                    email);
            for (Long userId : userIds) {
                List<Long> reportIds = jdbc.queryForList(
                        "SELECT report_id FROM item_reports WHERE reporter_id = ?",
                        Long.class,
                        userId);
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
                        jdbc.update("DELETE FROM notifications WHERE suggestion_id = ?", suggestionId);
                        jdbc.update("DELETE FROM match_review_history WHERE suggestion_id = ?", suggestionId);
                        jdbc.update("DELETE FROM match_factors WHERE suggestion_id = ?", suggestionId);
                        jdbc.update("DELETE FROM match_dismissals WHERE suggestion_id = ?", suggestionId);
                        jdbc.update("DELETE FROM match_suggestions WHERE suggestion_id = ?", suggestionId);
                    }
                    jdbc.update(
                            "DELETE FROM audit_logs WHERE resource_type = 'REPORT' AND resource_id = ?",
                            reportId);
                    jdbc.update("DELETE FROM notifications WHERE report_id = ?", reportId);
                    jdbc.update("DELETE FROM handover_records WHERE found_report_id = ?", reportId);
                    jdbc.update("DELETE FROM claim_evidence WHERE claim_id IN (SELECT claim_id FROM claims WHERE found_report_id = ?)",
                            reportId);
                    jdbc.update("DELETE FROM claim_status_history WHERE claim_id IN (SELECT claim_id FROM claims WHERE found_report_id = ?)",
                            reportId);
                    jdbc.update("DELETE FROM claim_declarations WHERE claim_id IN (SELECT claim_id FROM claims WHERE found_report_id = ?)",
                            reportId);
                    jdbc.update("DELETE FROM claims WHERE found_report_id = ?", reportId);
                    jdbc.update("DELETE FROM item_images WHERE report_id = ?", reportId);
                    jdbc.update("DELETE FROM custody_events WHERE found_report_id = ?", reportId);
                    jdbc.update("DELETE FROM item_state_history WHERE found_report_id = ?", reportId);
                    jdbc.update("DELETE FROM lost_recovery_history WHERE lost_report_id = ?", reportId);
                    jdbc.update("DELETE FROM report_status_history WHERE report_id = ?", reportId);
                    jdbc.update("DELETE FROM found_report_details WHERE report_id = ?", reportId);
                    jdbc.update("DELETE FROM lost_report_details WHERE report_id = ?", reportId);
                    jdbc.update("DELETE FROM item_reports WHERE report_id = ?", reportId);
                }

                jdbc.update("DELETE FROM audit_logs WHERE actor_id = ?", userId);
                jdbc.update("DELETE FROM revoked_tokens WHERE user_id = ?", userId);
                jdbc.update(
                        """
                        UPDATE admin_bootstrap_state
                        SET completed_at = NULL, completed_by = NULL
                        WHERE singleton_id = 1 AND completed_by = ?
                        """,
                        userId);
                jdbc.update(
                        "DELETE FROM user_roles WHERE user_id = ? OR assigned_by = ?",
                        userId,
                        userId);
                jdbc.update("DELETE FROM users WHERE user_id = ?", userId);
            }
        }
        for (Long categoryId : createdCategoryIds) {
            jdbc.update("DELETE FROM categories WHERE category_id = ?", categoryId);
        }
        createdCategoryIds.clear();
        for (Long locationId : createdCampusLocationIds) {
            jdbc.update("DELETE FROM campus_locations WHERE location_id = ?", locationId);
        }
        createdCampusLocationIds.clear();
        for (Long storageId : createdStorageLocationIds) {
            jdbc.update("DELETE FROM storage_locations WHERE storage_location_id = ?", storageId);
        }
        createdStorageLocationIds.clear();
        jdbc.update("DELETE FROM storage_locations WHERE storage_location_id = ?", storageLocationId);
        jdbc.update("DELETE FROM campus_locations WHERE location_id = ?", campusLocationId);
    }

    @Test
    void administratorsCanManageReferenceDataAndUsersCanEditTheirOwnProfile() throws Exception {
        assertEquals(403, get(reporter, "/api/v1/admin/categories").statusCode());
        assertEquals(200, get(admin, "/api/v1/admin/categories", adminBearer).statusCode());

        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
        String categoryName = "Integration Category " + suffix;
        String updatedCategoryName = "Updated Integration Category " + suffix;
        HttpResponse<String> categoryCreated = postJson(
                admin,
                "/api/v1/admin/categories",
                fetchCsrf(admin),
                new CategoryRequest("it_" + suffix, categoryName, false),
                adminBearer);
        assertEquals(201, categoryCreated.statusCode(), categoryCreated.body());
        CategoryResponse category = objectMapper.readValue(categoryCreated.body(), CategoryResponse.class);
        createdCategoryIds.add(category.categoryId());
        assertEquals("IT_" + suffix, category.code());
        assertFalse(category.active());
        assertFalse(get(newBrowser(), "/api/v1/categories").body().contains(categoryName));

        HttpResponse<String> categoryUpdated = putJson(
                admin,
                "/api/v1/admin/categories/" + category.categoryId(),
                fetchCsrf(admin),
                new CategoryRequest("it_" + suffix, updatedCategoryName, true),
                adminBearer);
        assertEquals(200, categoryUpdated.statusCode(), categoryUpdated.body());
        assertTrue(get(newBrowser(), "/api/v1/categories").body().contains(updatedCategoryName));
        assertEquals(200, putJson(
                admin,
                "/api/v1/admin/categories/" + category.categoryId(),
                fetchCsrf(admin),
                new CategoryRequest("it_" + suffix, updatedCategoryName, true),
                adminBearer).statusCode());

        assertEquals(204, delete(
                admin,
                "/api/v1/admin/categories/" + category.categoryId(),
                fetchCsrf(admin),
                adminBearer).statusCode());
        assertEquals(204, delete(
                admin,
                "/api/v1/admin/categories/" + category.categoryId(),
                fetchCsrf(admin),
                adminBearer).statusCode());
        assertFalse(get(newBrowser(), "/api/v1/categories").body().contains(updatedCategoryName));
        assertEquals(404, get(
                admin,
                "/api/v1/admin/categories/999999999",
                adminBearer).statusCode());
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE action_code = 'CATEGORY_CREATED' AND resource_type = 'CATEGORY'
                  AND resource_id = ? AND actor_id = ?
                """,
                Integer.class, category.categoryId(), adminId));
        assertEquals(2, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE action_code = 'CATEGORY_UPDATED' AND resource_type = 'CATEGORY'
                  AND resource_id = ? AND actor_id = ?
                """,
                Integer.class, category.categoryId(), adminId));
        assertEquals(2, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE action_code = 'CATEGORY_DEACTIVATED' AND resource_type = 'CATEGORY'
                  AND resource_id = ? AND actor_id = ?
                """,
                Integer.class, category.categoryId(), adminId));

        HttpResponse<String> locationCreated = postJson(
                admin,
                "/api/v1/admin/locations",
                fetchCsrf(admin),
                new LocationRequest("it_" + suffix, "Integration Building", "Test Wing", true),
                adminBearer);
        assertEquals(201, locationCreated.statusCode(), locationCreated.body());
        CampusLocationResponse location = objectMapper.readValue(
                locationCreated.body(),
                CampusLocationResponse.class);
        createdCampusLocationIds.add(location.locationId());
        assertEquals("IT_" + suffix, location.code());
        assertEquals("Test Wing", location.buildingName());

        HttpResponse<String> locationUpdated = putJson(
                admin,
                "/api/v1/admin/locations/" + location.locationId(),
                fetchCsrf(admin),
                new LocationRequest("it_" + suffix, "Updated Integration Building", null, true),
                adminBearer);
        assertEquals(200, locationUpdated.statusCode(), locationUpdated.body());
        assertTrue(get(newBrowser(), "/api/v1/locations").body().contains("Updated Integration Building"));
        assertEquals(200, putJson(
                admin,
                "/api/v1/admin/locations/" + location.locationId(),
                fetchCsrf(admin),
                new LocationRequest("it_" + suffix, "Updated Integration Building", null, true),
                adminBearer).statusCode());

        assertEquals(204, delete(
                admin,
                "/api/v1/admin/locations/" + location.locationId(),
                fetchCsrf(admin),
                adminBearer).statusCode());
        assertEquals(204, delete(
                admin,
                "/api/v1/admin/locations/" + location.locationId(),
                fetchCsrf(admin),
                adminBearer).statusCode());
        assertFalse(get(newBrowser(), "/api/v1/locations").body().contains("Updated Integration Building"));
        assertEquals(404, get(admin, "/api/v1/admin/locations/999999999", adminBearer).statusCode());
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE action_code = 'CAMPUS_LOCATION_CREATED' AND resource_type = 'CAMPUS_LOCATION'
                  AND resource_id = ? AND actor_id = ?
                """,
                Integer.class, location.locationId(), adminId));
        assertEquals(2, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE action_code = 'CAMPUS_LOCATION_UPDATED' AND resource_type = 'CAMPUS_LOCATION'
                  AND resource_id = ? AND actor_id = ?
                """,
                Integer.class, location.locationId(), adminId));
        assertEquals(2, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE action_code = 'CAMPUS_LOCATION_DEACTIVATED' AND resource_type = 'CAMPUS_LOCATION'
                  AND resource_id = ? AND actor_id = ?
                """,
                Integer.class, location.locationId(), adminId));

        HttpResponse<String> storageCreated = postJson(
                admin,
                "/api/v1/admin/storage-locations",
                fetchCsrf(admin),
                new StorageLocationRequest("it_store_" + suffix, "Integration Storage", campusLocationId, true),
                adminBearer);
        assertEquals(201, storageCreated.statusCode(), storageCreated.body());
        StorageLocationResponse createdStorage = objectMapper.readValue(
                storageCreated.body(), StorageLocationResponse.class);
        createdStorageLocationIds.add(createdStorage.storageLocationId());
        assertEquals(200, putJson(
                admin,
                "/api/v1/admin/storage-locations/" + createdStorage.storageLocationId(),
                fetchCsrf(admin),
                new StorageLocationRequest(
                        "it_store_" + suffix, "Updated Integration Storage", campusLocationId, true),
                adminBearer).statusCode());
        assertEquals(204, delete(
                admin,
                "/api/v1/admin/storage-locations/" + createdStorage.storageLocationId(),
                fetchCsrf(admin),
                adminBearer).statusCode());
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE action_code = 'STORAGE_LOCATION_CREATED' AND resource_type = 'STORAGE_LOCATION'
                  AND resource_id = ? AND actor_id = ?
                """,
                Integer.class, createdStorage.storageLocationId(), adminId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE action_code = 'STORAGE_LOCATION_UPDATED' AND resource_type = 'STORAGE_LOCATION'
                  AND resource_id = ? AND actor_id = ?
                """,
                Integer.class, createdStorage.storageLocationId(), adminId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE action_code = 'STORAGE_LOCATION_DEACTIVATED' AND resource_type = 'STORAGE_LOCATION'
                  AND resource_id = ? AND actor_id = ?
                """,
                Integer.class, createdStorage.storageLocationId(), adminId));

        HttpResponse<String> profile = get(reporter, "/api/v1/users/me");
        assertEquals(200, profile.statusCode(), profile.body());
        HttpResponse<String> updatedProfile = putJson(
                reporter,
                "/api/v1/users/me",
                fetchCsrf(reporter),
                new edu.university.lostfound.auth.UpdateProfileRequest("  Updated Reporter Name  "),
                null);
        assertEquals(200, updatedProfile.statusCode(), updatedProfile.body());
        assertTrue(updatedProfile.body().contains("\"displayName\":\"Updated Reporter Name\""));
        assertFalse(updatedProfile.body().contains("passwordHash"));
        assertEquals(200, putJson(
                reporter,
                "/api/v1/users/me",
                fetchCsrf(reporter),
                new edu.university.lostfound.auth.UpdateProfileRequest("Updated Reporter Name"),
                null).statusCode());
        assertEquals(403, putJson(
                reporter,
                "/api/v1/admin/categories/" + category.categoryId(),
                fetchCsrf(reporter),
                new CategoryRequest("it_" + suffix, "Forbidden Update", true),
                null).statusCode());
    }

    @Test
    void lostReportPrivateFieldsRemainOwnerOnlyAndRecoveryIsAudited() throws Exception {
        LostReportRequest request = lostRequest(
                "Blue wallet",
                "Blue leather wallet with a small stitched corner.",
                categoryOther,
                campusLocationId,
                "North Library entrance",
                LocalDateTime.now(ZoneOffset.UTC).minusDays(1),
                "A tiny star is engraved inside the fold.");
        HttpResponse<String> created = postJson(
                reporter,
                "/api/v1/reports/lost",
                fetchCsrf(reporter),
                request,
                null);
        assertEquals(201, created.statusCode(), created.body());
        OwnedReportResponse own = objectMapper.readValue(created.body(), OwnedReportResponse.class);
        assertEquals("SUBMITTED", own.publicationStatus());
        assertEquals("A tiny star is engraved inside the fold.", own.privateIdentifiers());
        assertEquals("OPEN", own.recoveryStatus());

        HttpResponse<String> moderationQueue = send(
                admin,
                "GET",
                "/api/v1/admin/reports?kind=LOST&status=SUBMITTED",
                null,
                null,
                adminBearer);
        assertEquals(200, moderationQueue.statusCode(), moderationQueue.body());
        assertTrue(moderationQueue.body().contains(Long.toString(own.reportId())));
        HttpResponse<String> moderatorDetails = send(
                admin,
                "GET",
                "/api/v1/admin/reports/" + own.reportId(),
                null,
                null,
                adminBearer);
        assertEquals(200, moderatorDetails.statusCode(), moderatorDetails.body());
        assertTrue(moderatorDetails.body().contains("tiny star"));

        assertEquals(404, get(newBrowser(), "/api/v1/items/" + own.reportId()).statusCode());
        HttpResponse<String> published = patchJson(
                admin,
                "/api/v1/admin/reports/" + own.reportId() + "/moderation",
                fetchCsrf(admin),
                new ModerationRequest("PUBLISHED", "Report details reviewed"),
                adminBearer);
        assertEquals(204, published.statusCode(), published.body());

        HttpResponse<String> publicView = get(newBrowser(), "/api/v1/items/" + own.reportId());
        assertEquals(200, publicView.statusCode(), publicView.body());
        assertFalse(publicView.body().contains("tiny star"));
        assertFalse(publicView.body().contains("privateIdentifiers"));

        RecoveryRequest recovered = new RecoveryRequest("Owner found the item.");
        HttpResponse<String> recovery = postJson(
                reporter,
                "/api/v1/reports/" + own.reportId() + "/recovery",
                fetchCsrf(reporter),
                recovered,
                null);
        assertEquals(200, recovery.statusCode(), recovery.body());
        assertEquals("RECOVERED", objectMapper.readValue(recovery.body(), OwnedReportResponse.class).recoveryStatus());
        assertEquals(404, get(newBrowser(), "/api/v1/items/" + own.reportId()).statusCode());
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM lost_recovery_history WHERE lost_report_id = ? AND to_status = 'RECOVERED'",
                Integer.class,
                own.reportId()));

        assertEquals(409, postJson(
                reporter,
                "/api/v1/reports/" + own.reportId() + "/recovery",
                fetchCsrf(reporter),
                recovered,
                null).statusCode());

        assertEquals(409, putJson(
                reporter,
                "/api/v1/reports/" + own.reportId(),
                fetchCsrf(reporter),
                new UpdateReportRequest(
                        "Blue wallet edited after recovery",
                        "Blue leather wallet edited after recovery.",
                        categoryOther,
                        campusLocationId,
                        "North Library entrance",
                        LocalDateTime.now(ZoneOffset.UTC).minusDays(1),
                        "A tiny star is engraved inside the fold.",
                        null,
                        null),
                null).statusCode());
        assertEquals(409, delete(
                reporter,
                "/api/v1/reports/" + own.reportId(),
                fetchCsrf(reporter)).statusCode());
    }

    @Test
    void publicSearchFindsCharacteristicWordFormsWithoutLeakingPrivateDataOrExpiredNotices()
            throws Exception {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC).withNano(0);
        OwnedReportResponse active = createLost(
                "Calculus textbook with handwritten notes",
                "Calculus textbook with a blue cover and handwritten notes in the margins.",
                categoryOther,
                "Teaching Building A, room 101",
                now.minusHours(5),
                "PRIVATE_COVER_NAME_HANDWRITING_SECRET");
        runModeration(active.reportId(), "PUBLISHED");

        HttpResponse<String> wordFormSearch = get(
                newBrowser(),
                "/api/v1/items?keyword=" + urlEncode("handwriting") + "&size=50");
        assertEquals(200, wordFormSearch.statusCode(), wordFormSearch.body());
        JsonNode wordFormContent = objectMapper.readTree(wordFormSearch.body()).path("content");
        assertTrue(containsReport(wordFormContent, active.reportId()), wordFormSearch.body());
        assertFalse(wordFormSearch.body().contains("PRIVATE_COVER_NAME_HANDWRITING_SECRET"));
        assertFalse(wordFormSearch.body().contains("privateIdentifiers"));

        HttpResponse<String> multiWordSearch = get(
                newBrowser(),
                "/api/v1/items?keyword=" + urlEncode("calculus textbook with handwriting") + "&size=50");
        assertEquals(200, multiWordSearch.statusCode(), multiWordSearch.body());
        assertTrue(containsReport(
                objectMapper.readTree(multiWordSearch.body()).path("content"),
                active.reportId()));

        HttpResponse<String> privateSearch = get(
                newBrowser(),
                "/api/v1/items?keyword=PRIVATE_COVER_NAME_HANDWRITING_SECRET");
        assertEquals(200, privateSearch.statusCode(), privateSearch.body());
        assertEquals(0, objectMapper.readTree(privateSearch.body()).path("totalItems").asInt());

        OwnedReportResponse expired = createLost(
                "Expired blue umbrella",
                "A blue folding umbrella that should no longer be public.",
                categoryOther,
                "North Library entrance",
                now.minusDays(20),
                "Private expired detail");
        runModeration(expired.reportId(), "PUBLISHED");
        jdbc.update(
                """
                UPDATE item_reports
                SET created_at = DATE_SUB(CURRENT_TIMESTAMP(6), INTERVAL 30 DAY),
                    expires_at = DATE_SUB(CURRENT_TIMESTAMP(6), INTERVAL 1 DAY),
                    occurred_at = DATE_SUB(CURRENT_TIMESTAMP(6), INTERVAL 25 DAY)
                WHERE report_id = ?
                """,
                expired.reportId());
        HttpResponse<String> expiredSearch = get(
                newBrowser(),
                "/api/v1/items?keyword=" + urlEncode("Expired blue umbrella"));
        assertEquals(200, expiredSearch.statusCode(), expiredSearch.body());
        assertEquals(0, objectMapper.readTree(expiredSearch.body()).path("totalItems").asInt());
        assertEquals(404, get(newBrowser(), "/api/v1/items/" + expired.reportId()).statusCode());
    }

    private boolean containsReport(JsonNode content, long reportId) {
        for (JsonNode item : content) {
            if (item.path("reportId").asLong() == reportId) {
                return true;
            }
        }
        return false;
    }

    @Test
    void foundReportSupportsDistinctSafekeepingAndHidesPrivateIdentifiers() throws Exception {
        FoundReportRequest finderHeld = foundRequest(
                "Silver key ring",
                "Three keys attached to a plain silver ring.",
                categoryKeys,
                campusLocationId,
                "East Lecture Hall",
                "FINDER_HELD",
                null,
                "One key has a tiny blue mark.");
        HttpResponse<String> finderCreated = postJson(
                reporter,
                "/api/v1/reports/found",
                fetchCsrf(reporter),
                finderHeld,
                null);
        assertEquals(201, finderCreated.statusCode(), finderCreated.body());
        OwnedReportResponse finderReport = objectMapper.readValue(finderCreated.body(), OwnedReportResponse.class);
        assertEquals("AVAILABLE", finderReport.foundItemStatus());
        assertEquals("FINDER_HELD", finderReport.storageArrangementCode());
        assertNull(finderReport.storageLocationId());

        FoundReportRequest tableHeld = foundRequest(
                "Red notebook",
                "Red notebook left near the science building.",
                categoryOther,
                campusLocationId,
                "Science Building",
                "UNATTENDED_COLLECTION_POINT",
                storageLocationId,
                "The inside cover has a handwritten note.");
        HttpResponse<String> tableCreated = postJson(
                reporter,
                "/api/v1/reports/found",
                fetchCsrf(reporter),
                tableHeld,
                null);
        assertEquals(201, tableCreated.statusCode(), tableCreated.body());
        OwnedReportResponse tableReport = objectMapper.readValue(tableCreated.body(), OwnedReportResponse.class);
        assertEquals("AVAILABLE", tableReport.foundItemStatus());
        assertEquals("UNATTENDED_COLLECTION_POINT", tableReport.storageArrangementCode());
        assertEquals(storageLocationId, tableReport.storageLocationId());

        FoundReportRequest officeAwaiting = foundRequest(
                "Black umbrella",
                "Black folding umbrella found near the main entrance.",
                categoryOther,
                campusLocationId,
                "Main Entrance",
                "DESIGNATED_OFFICE",
                storageLocationId,
                "A name is written on the inner tag.");
        HttpResponse<String> officeCreated = postJson(
                reporter,
                "/api/v1/reports/found",
                fetchCsrf(reporter),
                officeAwaiting,
                null);
        assertEquals(201, officeCreated.statusCode(), officeCreated.body());
        OwnedReportResponse officeReport = objectMapper.readValue(officeCreated.body(), OwnedReportResponse.class);
        assertEquals("AWAITING_STORAGE", officeReport.foundItemStatus());
        assertEquals("DESIGNATED_OFFICE", officeReport.storageArrangementCode());
        assertEquals(storageLocationId, officeReport.storageLocationId());

        HttpResponse<String> published = patchJson(
                admin,
                "/api/v1/admin/reports/" + finderReport.reportId() + "/moderation",
                fetchCsrf(admin),
                new ModerationRequest("PUBLISHED", "Reviewed"),
                adminBearer);
        assertEquals(204, published.statusCode());
        HttpResponse<String> publicItem = get(newBrowser(), "/api/v1/items/" + finderReport.reportId());
        assertEquals(200, publicItem.statusCode());
        assertFalse(publicItem.body().contains("tiny blue mark"));
        assertFalse(publicItem.body().contains("privateIdentifiers"));

        String ownedReports = reports();
        assertTrue(ownedReports.contains("Silver key ring"));
        assertTrue(ownedReports.contains("Red notebook"));
        assertTrue(ownedReports.contains("Black umbrella"));
    }

    @Test
    void reportImagesAreValidatedScopedAndShownOnlyOnEligibleReports() throws Exception {
        String universityId = "REPORT-IMAGE-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        HttpResponse<String> updatedProfile = putJson(
                reporter,
                "/api/v1/users/me",
                fetchCsrf(reporter),
                new edu.university.lostfound.auth.UpdateProfileRequest(
                        "Report Test User", universityId, "STUDENT", "Demonstration Department"),
                null);
        assertEquals(200, updatedProfile.statusCode(), updatedProfile.body());

        FoundReportRequest request = new FoundReportRequest(
                "Compact camera with a strap",
                "Black compact camera in a worn fabric case.",
                categoryOther,
                campusLocationId,
                "North Library reading room",
                LocalDateTime.now(ZoneOffset.UTC).minusHours(2),
                "FINDER_HELD",
                null,
                "DEMO PRIVATE CAMERA DETAIL",
                true);
        HttpResponse<String> created = postJson(
                reporter,
                "/api/v1/reports/found",
                fetchCsrf(reporter),
                request,
                null);
        assertEquals(201, created.statusCode(), created.body());
        OwnedReportResponse report = objectMapper.readValue(created.body(), OwnedReportResponse.class);
        assertTrue(report.valuable());
        assertTrue(report.images().isEmpty());

        HttpResponse<String> updateWithoutValuableFlag = putJson(
                reporter,
                "/api/v1/reports/" + report.reportId(),
                fetchCsrf(reporter),
                new UpdateReportRequest(
                        "Compact camera with a strap",
                        "Black compact camera in a worn fabric case.",
                        categoryOther,
                        campusLocationId,
                        "North Library reading room",
                        LocalDateTime.now(ZoneOffset.UTC).minusHours(2),
                        "DEMO PRIVATE CAMERA DETAIL",
                        "FINDER_HELD",
                        null),
                null);
        assertEquals(200, updateWithoutValuableFlag.statusCode(), updateWithoutValuableFlag.body());
        assertTrue(objectMapper.readTree(updateWithoutValuableFlag.body()).path("valuable").asBoolean());

        byte[] png = java.util.Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/p9sAAAAASUVORK5CYII=");
        HttpResponse<String> uploaded = postMultipart(
                reporter,
                "/api/v1/reports/" + report.reportId() + "/images",
                fetchCsrf(reporter),
                png,
                "image/png",
                "camera.png");
        assertEquals(201, uploaded.statusCode(), uploaded.body());
        long imageId = objectMapper.readTree(uploaded.body()).path("imageId").asLong();
        assertEquals("image/png", objectMapper.readTree(uploaded.body()).path("mediaType").asText());

        HttpResponse<String> ownerDetail = get(reporter, "/api/v1/reports/" + report.reportId());
        assertEquals(200, ownerDetail.statusCode(), ownerDetail.body());
        assertEquals(1, objectMapper.readTree(ownerDetail.body()).path("images").size());
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM item_images WHERE report_id = ?",
                Integer.class,
                report.reportId()));

        HttpResponse<String> unpublishedPublic = get(newBrowser(), "/api/v1/items/" + report.reportId());
        assertEquals(404, unpublishedPublic.statusCode());
        assertEquals(404, get(
                newBrowser(),
                "/api/v1/items/" + report.reportId() + "/images/" + imageId).statusCode());

        HttpResponse<String> ownerImage = get(
                reporter,
                "/api/v1/reports/" + report.reportId() + "/images/" + imageId);
        assertEquals(200, ownerImage.statusCode());
        assertTrue(ownerImage.headers().firstValue("content-type").orElse("").startsWith("image/png"));
        assertTrue(ownerImage.headers().firstValue("cache-control").orElse("").contains("no-store"));

        BrowserSession stranger = registerAndLogin(newEmail("image-stranger"));
        assertEquals(404, get(
                stranger,
                "/api/v1/reports/" + report.reportId() + "/images/" + imageId).statusCode());

        runModeration(report.reportId(), "PUBLISHED");
        HttpResponse<String> publicDetail = get(newBrowser(), "/api/v1/items/" + report.reportId());
        assertEquals(200, publicDetail.statusCode(), publicDetail.body());
        assertEquals(1, objectMapper.readTree(publicDetail.body()).path("images").size());
        assertTrue(objectMapper.readTree(publicDetail.body()).path("valuable").asBoolean());
        assertFalse(publicDetail.body().contains("DEMO PRIVATE CAMERA DETAIL"));
        assertFalse(publicDetail.body().contains(universityId));
        assertFalse(publicDetail.body().contains("Demonstration Department"));

        HttpResponse<String> publicImage = get(
                newBrowser(),
                "/api/v1/items/" + report.reportId() + "/images/" + imageId);
        assertEquals(200, publicImage.statusCode());
        assertTrue(publicImage.headers().firstValue("cache-control").orElse("").contains("public"));

        HttpResponse<String> publicSearch = get(
                newBrowser(),
                "/api/v1/items?keyword=" + urlEncode("Compact camera"));
        assertEquals(200, publicSearch.statusCode(), publicSearch.body());
        JsonNode searchContent = objectMapper.readTree(publicSearch.body()).path("content");
        assertEquals(1, searchContent.size());
        assertEquals(1, searchContent.get(0).path("images").size());

        byte[] notAnImage = "this is not an image".getBytes(StandardCharsets.UTF_8);
        assertEquals(400, postMultipart(
                reporter,
                "/api/v1/reports/" + report.reportId() + "/images",
                fetchCsrf(reporter),
                notAnImage,
                "image/png",
                "not-an-image.png").statusCode());

        for (int index = 0; index < 4; index++) {
            assertEquals(201, postMultipart(
                    reporter,
                    "/api/v1/reports/" + report.reportId() + "/images",
                    fetchCsrf(reporter),
                    png,
                    "image/png",
                    "extra-" + index + ".png").statusCode());
        }
        assertEquals(409, postMultipart(
                reporter,
                "/api/v1/reports/" + report.reportId() + "/images",
                fetchCsrf(reporter),
                png,
                "image/png",
                "too-many.png").statusCode());
        // Uploading photos on a published report returns it to moderation first.
        assertEquals("IN_REVIEW", publicationStatus(report.reportId()));
        assertEquals(404, get(newBrowser(), "/api/v1/items/" + report.reportId()).statusCode());
        runModeration(report.reportId(), "PUBLISHED");
        assertEquals("PUBLISHED", publicationStatus(report.reportId()));

        assertEquals(204, delete(
                reporter,
                "/api/v1/reports/" + report.reportId() + "/images/" + imageId,
                fetchCsrf(reporter)).statusCode());
        assertEquals("IN_REVIEW", publicationStatus(report.reportId()));
        runModeration(report.reportId(), "PUBLISHED");
        HttpResponse<String> afterDelete = get(newBrowser(), "/api/v1/items/" + report.reportId());
        assertEquals(200, afterDelete.statusCode(), afterDelete.body());
        assertEquals(4, objectMapper.readTree(afterDelete.body()).path("images").size());
    }

    @Test
    void returnedFoundItemPhotosAreRemovedFromPublicViewAndImageRoute() throws Exception {
        FoundReportRequest request = new FoundReportRequest(
                "Returned blue wallet",
                "Blue leather wallet that has now been collected by its owner.",
                categoryOther,
                campusLocationId,
                "North Library reading room",
                LocalDateTime.now(ZoneOffset.UTC).minusHours(1),
                "FINDER_HELD",
                null,
                "PRIVATE RETURNED WALLET DETAIL");
        HttpResponse<String> created = postJson(
                reporter,
                "/api/v1/reports/found",
                fetchCsrf(reporter),
                request,
                null);
        assertEquals(201, created.statusCode(), created.body());
        long reportId = objectMapper.readTree(created.body()).path("reportId").asLong();

        byte[] png = java.util.Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/p9sAAAAASUVORK5CYII=");
        HttpResponse<String> uploaded = postMultipart(
                reporter,
                "/api/v1/reports/" + reportId + "/images",
                fetchCsrf(reporter),
                png,
                "image/png",
                "returned-wallet.png");
        assertEquals(201, uploaded.statusCode(), uploaded.body());
        long imageId = objectMapper.readTree(uploaded.body()).path("imageId").asLong();

        runModeration(reportId, "PUBLISHED");
        HttpResponse<String> published = get(newBrowser(), "/api/v1/items/" + reportId);
        assertEquals(200, published.statusCode(), published.body());
        assertEquals(1, objectMapper.readTree(published.body()).path("images").size());
        assertEquals(200, get(
                newBrowser(),
                "/api/v1/items/" + reportId + "/images/" + imageId).statusCode());

        jdbc.update(
                "UPDATE found_report_details SET found_item_status = 'RETURNED' WHERE report_id = ?",
                reportId);

        HttpResponse<String> returnedPublic = get(newBrowser(), "/api/v1/items/" + reportId);
        assertEquals(200, returnedPublic.statusCode(), returnedPublic.body());
        JsonNode returnedNode = objectMapper.readTree(returnedPublic.body());
        assertEquals(0, returnedNode.path("images").size());
        assertEquals("DEFAULT", returnedNode.path("imageOrigin").asText());
        assertEquals("wallet", returnedNode.path("defaultImageKey").asText());
        assertEquals(404, get(
                newBrowser(),
                "/api/v1/items/" + reportId + "/images/" + imageId).statusCode());
        assertEquals(200, get(
                reporter,
                "/api/v1/reports/" + reportId + "/images/" + imageId).statusCode());
    }

    @Test
    void concurrentPhotoUploadsCannotExceedTheFivePhotoLimit() throws Exception {
        FoundReportRequest request = new FoundReportRequest(
                "Silver bicycle lock",
                "Silver combination bicycle lock with a scratched dial.",
                categoryOther,
                campusLocationId,
                "North Library reading room",
                LocalDateTime.now(ZoneOffset.UTC).minusHours(2),
                "FINDER_HELD",
                null,
                "PRIVATE CONCURRENT IMAGE DETAIL",
                false);
        HttpResponse<String> created = postJson(
                reporter,
                "/api/v1/reports/found",
                fetchCsrf(reporter),
                request,
                null);
        assertEquals(201, created.statusCode(), created.body());
        long reportId = objectMapper.readTree(created.body()).path("reportId").asLong();

        byte[] png = java.util.Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/p9sAAAAASUVORK5CYII=");
        for (int index = 0; index < 4; index++) {
            // Spring Security rotates the XSRF cookie after each authenticated
            // response, so fetch the current token before every upload.
            HttpResponse<String> preRace = postMultipart(
                    reporter,
                    "/api/v1/reports/" + reportId + "/images",
                    fetchCsrf(reporter),
                    png,
                    "image/png",
                    "pre-race-" + index + ".png");
            assertEquals(201, preRace.statusCode(), preRace.body());
        }

        // Each concurrent upload uses its own browser session (and therefore
        // its own cookie jar and rotating CSRF token) for the same reporter.
        BrowserSession reporterTwo = newBrowser();
        assertEquals(200, postJson(
                reporterTwo,
                "/api/v1/auth/login",
                fetchCsrf(reporterTwo),
                new LoginRequest(emailPrefix + "-reporter@example.test", TEST_PASSWORD),
                null).statusCode());
        String csrfOne = fetchCsrf(reporter);
        String csrfTwo = fetchCsrf(reporterTwo);

        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> firstUpload = () -> {
                barrier.await(5, TimeUnit.SECONDS);
                return postMultipart(
                                reporter,
                                "/api/v1/reports/" + reportId + "/images",
                                csrfOne,
                                png,
                                "image/png",
                                "race-a-" + UUID.randomUUID() + ".png")
                        .statusCode();
            };
            Callable<Integer> secondUpload = () -> {
                barrier.await(5, TimeUnit.SECONDS);
                return postMultipart(
                                reporterTwo,
                                "/api/v1/reports/" + reportId + "/images",
                                csrfTwo,
                                png,
                                "image/png",
                                "race-b-" + UUID.randomUUID() + ".png")
                        .statusCode();
            };
            Future<Integer> first = pool.submit(firstUpload);
            Future<Integer> second = pool.submit(secondUpload);
            List<Integer> statuses = new ArrayList<>(List.of(
                    first.get(20, TimeUnit.SECONDS),
                    second.get(20, TimeUnit.SECONDS)));
            statuses.sort(Integer::compareTo);
            assertEquals(List.of(201, 409), statuses);
        } finally {
            pool.shutdownNow();
        }

        assertEquals(5, jdbc.queryForObject(
                "SELECT COUNT(*) FROM item_images WHERE report_id = ?",
                Integer.class,
                reportId));
    }

    @Test
    void combinedFiltersAndPaginationReturnOnlyMatchingPublishedReports() throws Exception {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC).withNano(0);
        OwnedReportResponse first = createAndPublishLost(
                "Blue wallet A",
                "Blue wallet found in a fabric bag.",
                categoryOther,
                "North Library lobby",
                now.minusHours(20));
        OwnedReportResponse second = createAndPublishLost(
                "Blue wallet B",
                "Blue wallet with a brass clasp.",
                categoryOther,
                "North Library second floor",
                now.minusHours(4));
        createAndPublishLost(
                "Black keys",
                "A ring of black keys.",
                categoryKeys,
                "Science Building",
                now.minusHours(2));

        String query = "/api/v1/items?kind=LOST"
                + "&keyword=" + urlEncode("blue wallet")
                + "&categoryId=" + categoryOther
                + "&location=" + urlEncode("North Library")
                + "&from=" + urlEncode(now.minusDays(2).toString())
                + "&to=" + urlEncode(now.toString())
                + "&sort=createdAt&direction=DESC&page=0&size=1";
        HttpResponse<String> firstPage = get(newBrowser(), query);
        assertEquals(200, firstPage.statusCode(), firstPage.body());
        JsonNode firstPageJson = objectMapper.readTree(firstPage.body());
        assertEquals(2, firstPageJson.path("totalItems").asInt());
        assertEquals(2, firstPageJson.path("totalPages").asInt());
        assertEquals(1, firstPageJson.path("content").size());
        long pageZeroId = firstPageJson.path("content").get(0).path("reportId").asLong();
        assertTrue(pageZeroId == first.reportId() || pageZeroId == second.reportId());
        assertFalse(firstPage.body().contains("privateIdentifiers"));

        HttpResponse<String> secondPage = get(newBrowser(), query.replace("page=0", "page=1"));
        assertEquals(200, secondPage.statusCode(), secondPage.body());
        assertEquals(1, objectMapper.readTree(secondPage.body()).path("content").size());
        long pageOneId = objectMapper.readTree(secondPage.body()).path("content").get(0).path("reportId").asLong();
        assertTrue(pageOneId == first.reportId() || pageOneId == second.reportId());
        assertTrue(pageOneId != pageZeroId);
    }

    @Test
    void ownersCanEditAndWithdrawTheirOwnReportsButCannotReadOtherPrivateDetails() throws Exception {
        OwnedReportResponse report = createLost(
                "Green scarf",
                "Green knitted scarf with a short fringe.",
                categoryOther,
                "Gym entrance",
                LocalDateTime.now(ZoneOffset.UTC).minusDays(1),
                "A small repair is on the left end.");
        BrowserSession stranger = registerAndLogin(newEmail("stranger"));

        assertEquals(404, get(stranger, "/api/v1/reports/" + report.reportId()).statusCode());
        UpdateReportRequest update = new UpdateReportRequest(
                "Green wool scarf",
                "Green wool scarf with a short fringe.",
                categoryOther,
                campusLocationId,
                "Gym entrance",
                LocalDateTime.now(ZoneOffset.UTC).minusHours(2),
                "A small repair is on the left end.",
                null,
                null);
        HttpResponse<String> changed = putJson(
                reporter,
                "/api/v1/reports/" + report.reportId(),
                fetchCsrf(reporter),
                update,
                null);
        assertEquals(200, changed.statusCode(), changed.body());
        assertTrue(changed.body().contains("Green wool scarf"));
        assertTrue(changed.body().contains("small repair"));

        HttpResponse<String> strangerEdit = putJson(
                stranger,
                "/api/v1/reports/" + report.reportId(),
                fetchCsrf(stranger),
                update,
                null);
        assertEquals(404, strangerEdit.statusCode());

        HttpResponse<String> withdrawn = delete(
                reporter,
                "/api/v1/reports/" + report.reportId(),
                fetchCsrf(reporter));
        assertEquals(204, withdrawn.statusCode());
        assertEquals(404, get(newBrowser(), "/api/v1/items/" + report.reportId()).statusCode());
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM item_reports WHERE report_id = ? AND publication_status = 'WITHDRAWN'",
                Integer.class,
                report.reportId()));
    }

    @Test
    void editingPublicDetailsOfPublishedReportReturnsItToModeration() throws Exception {
        OwnedReportResponse report = createAndPublishLost(
                "Blue umbrella",
                "Blue folding umbrella with a wooden handle.",
                categoryOther,
                "North Library lobby",
                LocalDateTime.now(ZoneOffset.UTC).minusHours(2).withNano(0));
        long reportId = report.reportId();
        assertEquals("PUBLISHED", publicationStatus(reportId));
        assertEquals(200, get(newBrowser(), "/api/v1/items/" + reportId).statusCode());

        // Changing only private identifiers keeps an approved report published.
        HttpResponse<String> privateOnly = putJson(
                reporter,
                "/api/v1/reports/" + reportId,
                fetchCsrf(reporter),
                new UpdateReportRequest(
                        report.title(),
                        report.publicDescription(),
                        report.categoryId(),
                        report.eventLocationId(),
                        report.eventLocationDescription(),
                        report.occurredAt(),
                        "Updated private identifier only",
                        null,
                        null),
                null);
        assertEquals(200, privateOnly.statusCode(), privateOnly.body());
        assertEquals(
                "PUBLISHED",
                objectMapper.readTree(privateOnly.body()).path("publicationStatus").asText());
        assertEquals(200, get(newBrowser(), "/api/v1/items/" + reportId).statusCode());
        assertEquals(0, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM report_status_history
                WHERE report_id = ? AND from_status = 'PUBLISHED'
                """,
                Integer.class,
                reportId));

        // A public-facing change on a published report sends it back to moderation.
        HttpResponse<String> publicEdit = putJson(
                reporter,
                "/api/v1/reports/" + reportId,
                fetchCsrf(reporter),
                new UpdateReportRequest(
                        "Red umbrella with wooden handle",
                        "Red folding umbrella with a wooden handle and a small tear.",
                        report.categoryId(),
                        report.eventLocationId(),
                        report.eventLocationDescription(),
                        report.occurredAt(),
                        "Updated private identifier only",
                        null,
                        null),
                null);
        assertEquals(200, publicEdit.statusCode(), publicEdit.body());
        assertEquals(
                "IN_REVIEW",
                objectMapper.readTree(publicEdit.body()).path("publicationStatus").asText());
        assertEquals(404, get(newBrowser(), "/api/v1/items/" + reportId).statusCode());
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM report_status_history
                WHERE report_id = ? AND from_status = 'PUBLISHED' AND to_status = 'IN_REVIEW'
                  AND changed_by = (SELECT reporter_id FROM item_reports WHERE report_id = ?)
                """,
                Integer.class,
                reportId,
                reportId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE action_code = 'REPORT_RESUBMITTED_FOR_REVIEW'
                  AND resource_type = 'REPORT' AND resource_id = ?
                """,
                Integer.class,
                reportId));

        // An administrator re-approves the edited report through the normal moderation flow.
        runModeration(reportId, "PUBLISHED");
        assertEquals("PUBLISHED", publicationStatus(reportId));
        HttpResponse<String> publicAgain = get(newBrowser(), "/api/v1/items/" + reportId);
        assertEquals(200, publicAgain.statusCode(), publicAgain.body());
        assertTrue(publicAgain.body().contains("Red umbrella with wooden handle"));
        assertFalse(publicAgain.body().contains("Updated private identifier only"));
    }

    @Test
    void photoChangesOnPublishedReportReturnItToModeration() throws Exception {
        OwnedReportResponse report = createAndPublishLost(
                "Black laptop sleeve",
                "Black neoprene laptop sleeve with a zipper.",
                categoryOther,
                "North Library lobby",
                LocalDateTime.now(ZoneOffset.UTC).minusHours(1));
        long reportId = report.reportId();
        byte[] png = java.util.Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/p9sAAAAASUVORK5CYII=");

        HttpResponse<String> uploaded = postMultipart(
                reporter,
                "/api/v1/reports/" + reportId + "/images",
                fetchCsrf(reporter),
                png,
                "image/png",
                "sleeve.png");
        assertEquals(201, uploaded.statusCode(), uploaded.body());
        long imageId = objectMapper.readTree(uploaded.body()).path("imageId").asLong();
        assertEquals("IN_REVIEW", publicationStatus(reportId));
        assertEquals(404, get(newBrowser(), "/api/v1/items/" + reportId).statusCode());
        runModeration(reportId, "PUBLISHED");
        assertEquals(200, get(newBrowser(), "/api/v1/items/" + reportId).statusCode());

        HttpResponse<String> replaced = putMultipart(
                reporter,
                "/api/v1/reports/" + reportId + "/images/" + imageId,
                fetchCsrf(reporter),
                png,
                "image/png",
                "sleeve-replacement.png");
        assertEquals(200, replaced.statusCode(), replaced.body());
        assertEquals("IN_REVIEW", publicationStatus(reportId));
        assertEquals(404, get(newBrowser(), "/api/v1/items/" + reportId).statusCode());
        runModeration(reportId, "PUBLISHED");
        assertEquals(200, get(newBrowser(), "/api/v1/items/" + reportId).statusCode());

        assertEquals(204, delete(
                reporter,
                "/api/v1/reports/" + reportId + "/images/" + imageId,
                fetchCsrf(reporter)).statusCode());
        assertEquals("IN_REVIEW", publicationStatus(reportId));
        assertEquals(404, get(newBrowser(), "/api/v1/items/" + reportId).statusCode());
        runModeration(reportId, "PUBLISHED");
        assertEquals(200, get(newBrowser(), "/api/v1/items/" + reportId).statusCode());

        assertEquals(3, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM report_status_history
                WHERE report_id = ? AND from_status = 'PUBLISHED' AND to_status = 'IN_REVIEW'
                  AND reason LIKE 'Report photo changed%'
                """,
                Integer.class,
                reportId));
        assertEquals(3, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE action_code = 'REPORT_RESUBMITTED_FOR_REVIEW'
                  AND resource_type = 'REPORT' AND resource_id = ?
                """,
                Integer.class,
                reportId));
    }

    @Test
    void expirySweepWarnsOnceAndArchivesExpiredReportsIdempotently() throws Exception {
        OwnedReportResponse report = createAndPublishLost(
                "Grey water bottle",
                "Grey metal water bottle with a sticker.",
                categoryOther,
                "Sports Centre",
                LocalDateTime.now(ZoneOffset.UTC).minusHours(3));
        long reportId = report.reportId();
        LocalDateTime expiresAt = jdbc.queryForObject(
                "SELECT expires_at FROM item_reports WHERE report_id = ?",
                LocalDateTime.class,
                reportId);
        assertNotNull(expiresAt);
        long expiryDays = java.time.Duration.between(
                LocalDateTime.now(ZoneOffset.UTC), expiresAt).toDays();
        assertTrue(expiryDays >= 89 && expiryDays <= 90, "Unexpected default expiry: " + expiresAt);

        // Inside the warning window (expires in two days).
        jdbc.update(
                """
                UPDATE item_reports
                SET expires_at = ?, expiry_warning_sent_at = NULL
                WHERE report_id = ?
                """,
                java.sql.Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC).plusDays(2)),
                reportId);
        ReportExpiryService.SweepResult firstSweep = reportExpiryService.runSweep();
        assertTrue(firstSweep.warningsSent() >= 1);
        assertNotNull(jdbc.queryForObject(
                "SELECT expiry_warning_sent_at FROM item_reports WHERE report_id = ?",
                LocalDateTime.class,
                reportId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE report_id = ? AND event_type = 'REPORT_EXPIRING'
                  AND recipient_id = (SELECT reporter_id FROM item_reports WHERE report_id = ?)
                """,
                Integer.class,
                reportId,
                reportId));
        ReportExpiryService.SweepResult secondSweep = reportExpiryService.runSweep();
        assertEquals(0, secondSweep.warningsSent());
        assertEquals(0, secondSweep.archived());
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE report_id = ? AND event_type = 'REPORT_EXPIRING'
                """,
                Integer.class,
                reportId));

        // Expired report: archived once with history, audit and a notification.
        jdbc.update(
                "UPDATE item_reports SET expires_at = TIMESTAMPADD(MICROSECOND, 1, created_at) WHERE report_id = ?",
                reportId);
        ReportExpiryService.SweepResult thirdSweep = reportExpiryService.runSweep();
        assertTrue(thirdSweep.archived() >= 1);
        assertEquals("ARCHIVED", publicationStatus(reportId));
        assertEquals(404, get(newBrowser(), "/api/v1/items/" + reportId).statusCode());
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM report_status_history
                WHERE report_id = ? AND from_status = 'PUBLISHED' AND to_status = 'ARCHIVED'
                  AND changed_by IS NULL
                """,
                Integer.class,
                reportId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM audit_logs
                WHERE action_code = 'REPORT_ARCHIVED_AUTOMATICALLY'
                  AND resource_type = 'REPORT' AND resource_id = ?
                """,
                Integer.class,
                reportId));
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE report_id = ? AND event_type = 'REPORT_ARCHIVED'
                """,
                Integer.class,
                reportId));

        ReportExpiryService.SweepResult fourthSweep = reportExpiryService.runSweep();
        assertEquals(0, fourthSweep.archived());
        assertEquals(1, jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM notifications
                WHERE report_id = ? AND event_type = 'REPORT_ARCHIVED'
                """,
                Integer.class,
                reportId));
    }

    @Test
    void expirySweepSkipsReportsWithActiveClaimsScheduledHandoversOrReservedItems() throws Exception {
        BrowserSession expiryClaimant = registerAndLogin(newEmail("expiry-claimant"));
        assertNotNull(expiryClaimant);
        long claimantId = jdbc.queryForObject(
                "SELECT user_id FROM users WHERE email = ?",
                Long.class,
                emailPrefix + "-expiry-claimant@example.test");

        long claimedReportId = createAndPublishFound("Wallet with active claim");
        long handoverReportId = createAndPublishFound("Wallet with scheduled handover");
        long reservedReportId = createAndPublishFound("Wallet reserved for collection");

        jdbc.update(
                "INSERT INTO claims (found_report_id, claimant_id, status, private_submission) VALUES (?, ?, 'PENDING', ?)",
                claimedReportId,
                claimantId,
                "Fixture claim");
        jdbc.update(
                "INSERT INTO claims (found_report_id, claimant_id, status, private_submission) VALUES (?, ?, 'CANCELLED', ?)",
                handoverReportId,
                claimantId,
                "Cancelled fixture claim");
        long handoverClaimId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update(
                """
                INSERT INTO handover_records
                    (found_report_id, claim_id, recorded_by, outcome, scheduled_at)
                VALUES (?, ?, ?, 'SCHEDULED', ?)
                """,
                handoverReportId,
                handoverClaimId,
                adminId,
                java.sql.Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC).plusHours(1)));
        jdbc.update(
                "UPDATE found_report_details SET found_item_status = 'RESERVED_FOR_COLLECTION' WHERE report_id = ?",
                reservedReportId);

        for (long reportId : new long[] {claimedReportId, handoverReportId, reservedReportId}) {
            jdbc.update(
                    "UPDATE item_reports SET expires_at = TIMESTAMPADD(MICROSECOND, 1, created_at) WHERE report_id = ?",
                    reportId);
        }

        ReportExpiryService.SweepResult sweep = reportExpiryService.runSweep();
        assertEquals(0, sweep.archived());
        for (long reportId : new long[] {claimedReportId, handoverReportId, reservedReportId}) {
            assertEquals("PUBLISHED", publicationStatus(reportId));
            assertEquals(0, jdbc.queryForObject(
                    """
                    SELECT COUNT(*) FROM notifications
                    WHERE report_id = ? AND event_type = 'REPORT_ARCHIVED'
                    """,
                    Integer.class,
                    reportId));
        }
    }

    private long createAndPublishFound(String title) throws Exception {
        FoundReportRequest request = foundRequest(
                title,
                "Black leather wallet found in the library with a silver clasp.",
                categoryOther,
                campusLocationId,
                "Main Library",
                "FINDER_HELD",
                null,
                "Private fixture detail");
        HttpResponse<String> created = postJson(
                reporter,
                "/api/v1/reports/found",
                fetchCsrf(reporter),
                request,
                null);
        assertEquals(201, created.statusCode(), created.body());
        long reportId = objectMapper.readTree(created.body()).path("reportId").asLong();
        runModeration(reportId, "PUBLISHED");
        return reportId;
    }

    private String publicationStatus(long reportId) {
        return jdbc.queryForObject(
                "SELECT publication_status FROM item_reports WHERE report_id = ?",
                String.class,
                reportId);
    }

    private OwnedReportResponse createLost(
            String title,
            String description,
            long categoryId,
            String location,
            LocalDateTime occurredAt,
            String privateIdentifiers) throws Exception {
        HttpResponse<String> response = postJson(
                reporter,
                "/api/v1/reports/lost",
                fetchCsrf(reporter),
                lostRequest(title, description, categoryId, campusLocationId, location, occurredAt, privateIdentifiers),
                null);
        assertEquals(201, response.statusCode(), response.body());
        return objectMapper.readValue(response.body(), OwnedReportResponse.class);
    }

    private OwnedReportResponse createAndPublishLost(
            String title,
            String description,
            long categoryId,
            String location,
            LocalDateTime occurredAt) throws Exception {
        OwnedReportResponse report = createLost(title, description, categoryId, location, occurredAt, "Private test detail");
        HttpResponse<String> moderated = patchJson(
                admin,
                "/api/v1/admin/reports/" + report.reportId() + "/moderation",
                fetchCsrf(admin),
                new ModerationRequest("PUBLISHED", "Test report reviewed"),
                adminBearer);
        assertEquals(204, moderated.statusCode(), moderated.body());
        return report;
    }

    private void runModeration(long reportId, String status) throws Exception {
        assertEquals(204, patchJson(
                admin,
                "/api/v1/admin/reports/" + reportId + "/moderation",
                fetchCsrf(admin),
                new ModerationRequest(status, "Test report reviewed"),
                adminBearer).statusCode());
    }

    private FoundReportRequest foundRequest(
            String title,
            String description,
            long categoryId,
            Long locationId,
            String location,
            String arrangementCode,
            Long storageLocationId,
            String privateIdentifiers) {
        return new FoundReportRequest(
                title,
                description,
                categoryId,
                locationId,
                location,
                LocalDateTime.now(ZoneOffset.UTC).minusMinutes(30),
                arrangementCode,
                storageLocationId,
                privateIdentifiers);
    }

    private LostReportRequest lostRequest(
            String title,
            String description,
            long categoryId,
            Long locationId,
            String location,
            LocalDateTime occurredAt,
            String privateIdentifiers) {
        return new LostReportRequest(
                title,
                description,
                categoryId,
                locationId,
                location,
                occurredAt,
                privateIdentifiers);
    }

    private BrowserSession registerAndLogin(String email) throws Exception {
        testEmails.add(email);
        BrowserSession browser = newBrowser();
        HttpResponse<String> registered = postJson(
                browser,
                "/api/v1/auth/register",
                fetchCsrf(browser),
                new RegisterRequest(email, "Report Test User", TEST_PASSWORD),
                null);
        assertEquals(201, registered.statusCode(), registered.body());
        HttpResponse<String> login = postJson(
                browser,
                "/api/v1/auth/login",
                fetchCsrf(browser),
                new LoginRequest(email, TEST_PASSWORD),
                null);
        assertEquals(200, login.statusCode(), login.body());
        return browser;
    }

    private String reports() throws Exception {
        return get(reporter, "/api/v1/reports/mine?kind=FOUND").body();
    }

    private String newEmail(String label) {
        String email = emailPrefix + "-" + label + "@example.test";
        testEmails.add(email);
        return email;
    }

    private String urlEncode(String value) {
        return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8);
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
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .header("Accept", "application/json")
                .GET()
                .build();
        return browser.client().send(request, HttpResponse.BodyHandlers.ofString());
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
        return send(browser, "POST", path, csrf, objectMapper.writeValueAsString(body), bearerToken);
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

    private HttpResponse<String> patchJson(
            BrowserSession browser,
            String path,
            String csrf,
            Object body,
            String bearerToken) throws Exception {
        return send(browser, "PATCH", path, csrf, objectMapper.writeValueAsString(body), bearerToken);
    }

    private HttpResponse<String> delete(
            BrowserSession browser,
            String path,
            String csrf) throws Exception {
        return send(browser, "DELETE", path, csrf, null, null);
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
        java.io.ByteArrayOutputStream body = new java.io.ByteArrayOutputStream();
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

    private HttpResponse<String> putMultipart(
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
        java.io.ByteArrayOutputStream body = new java.io.ByteArrayOutputStream();
        body.write(prefix);
        body.write(content);
        body.write(suffix);
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .header("Accept", "application/json")
                .header("X-XSRF-TOKEN", csrf)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .PUT(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build();
        return browser.client().send(request, HttpResponse.BodyHandlers.ofString());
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
