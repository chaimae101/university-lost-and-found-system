package edu.university.lostfound.notifications;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Type;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import edu.university.lostfound.auth.AuthUser;
import edu.university.lostfound.auth.UserRepository;
import edu.university.lostfound.claims.ClaimDecisionRequest;
import edu.university.lostfound.claims.ClaimService;
import edu.university.lostfound.claims.ClaimStatus;
import edu.university.lostfound.claims.ClaimSubmissionRequest;
import edu.university.lostfound.reports.FoundReportRequest;
import edu.university.lostfound.reports.ModerationRequest;
import edu.university.lostfound.reports.ReportService;
import edu.university.lostfound.security.JwtTokenService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class NotificationWebSocketIntegrationTest {

    private static final String PASSWORD = "Notification WebSocket Password 81!";

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenService jwtTokens;

    @Autowired
    private ReportService reports;

    @Autowired
    private ClaimService claims;

    @Autowired
    private NotificationService notifications;

    private String emailPrefix;
    private long reporterId;
    private long claimantId;
    private long administratorId;
    private long reportId;
    private long claimId;
    private String claimantToken;

    @BeforeEach
    void createWebSocketFixture() {
        emailPrefix = "notification-ws-it-" + UUID.randomUUID();
        reporterId = createUser("reporter", false);
        claimantId = createUser("claimant", false);
        administratorId = createUser("admin", true);
        long categoryId = jdbc.queryForObject(
                "SELECT category_id FROM categories WHERE category_code = 'OTHER'",
                Long.class);
        reportId = reports.createFound(
                reporterId,
                new FoundReportRequest(
                        "WebSocket notification test item",
                        "Synthetic report for real-time notification tests.",
                        categoryId,
                        null,
                        "Main campus property desk",
                        LocalDateTime.now(ZoneOffset.UTC).minusHours(2),
                        "FINDER_HELD",
                        null,
                        "PRIVATE_WEBSOCKET_IDENTIFIER"))
                .reportId();
        reports.moderate(
                reportId,
                administratorId,
                new ModerationRequest("PUBLISHED", "Synthetic WebSocket fixture."));
        claimId = claims.submit(
                claimantId,
                new ClaimSubmissionRequest(reportId, "The claimant knows the synthetic WebSocket mark.", true, "WebSocket claimant"))
                .claimId();
        claimantToken = jwtTokens.issue(users.findById(claimantId).orElseThrow()).value();
    }

    @AfterEach
    void cleanWebSocketFixture() {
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
        jdbc.update("DELETE FROM notifications WHERE claim_id = ?", claimId);
        jdbc.update("DELETE FROM notifications WHERE report_id = ?", reportId);
        jdbc.update("DELETE FROM audit_logs WHERE resource_type = 'CLAIM' AND resource_id = ?", claimId);
        jdbc.update("DELETE FROM audit_logs WHERE resource_type = 'REPORT' AND resource_id = ?", reportId);
        jdbc.update("DELETE FROM claimant_responses WHERE claim_id = ?", claimId);
        jdbc.update("DELETE FROM claim_evidence WHERE claim_id = ?", claimId);
        jdbc.update("DELETE FROM claim_status_history WHERE claim_id = ?", claimId);
        jdbc.update("DELETE FROM claim_declarations WHERE claim_id = ?", claimId);
        jdbc.update("DELETE FROM claims WHERE claim_id = ?", claimId);
        jdbc.update("DELETE FROM custody_events WHERE found_report_id = ?", reportId);
        jdbc.update("DELETE FROM item_state_history WHERE found_report_id = ?", reportId);
        jdbc.update("DELETE FROM report_status_history WHERE report_id = ?", reportId);
        jdbc.update("DELETE FROM found_report_details WHERE report_id = ?", reportId);
        jdbc.update("DELETE FROM item_reports WHERE report_id = ?", reportId);
        for (String email : List.of(
                emailPrefix + "-reporter@example.test",
                emailPrefix + "-claimant@example.test",
                emailPrefix + "-admin@example.test")) {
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
    void connectedClaimantReceivesClaimDecisionPushAfterCommit() throws Exception {
        WebSocketStompClient client = stompClient();
        StompSession session = connect(client, claimantToken);
        try {
            CompletableFuture<NotificationResponse> received = new CompletableFuture<>();
            session.subscribe("/user/queue/notifications", new StompFrameHandler() {
                @Override
                public Type getPayloadType(StompHeaders headers) {
                    return NotificationResponse.class;
                }

                @Override
                public void handleFrame(StompHeaders headers, Object payload) {
                    received.complete((NotificationResponse) payload);
                }
            });
            // Give the broker a moment to register the user destination.
            TimeUnit.MILLISECONDS.sleep(400);

            claims.decide(
                    claimId,
                    administratorId,
                    new ClaimDecisionRequest(ClaimStatus.APPROVED, "Synthetic approval for live push."));

            NotificationResponse pushed = received.get(10, TimeUnit.SECONDS);
            assertEquals("CLAIM_STATUS_CHANGED", pushed.eventType());
            assertEquals(claimId, pushed.claimId());
            assertEquals(claimantId, jdbc.queryForObject(
                    "SELECT recipient_id FROM notifications WHERE notification_id = ?",
                    Long.class,
                    pushed.notificationId()));
        } finally {
            session.disconnect();
            client.stop();
        }
    }

    @Test
    void duplicateLogicalEventsArePersistedAndPushedOnlyOnce() throws Exception {
        WebSocketStompClient client = stompClient();
        StompSession session = connect(client, claimantToken);
        try {
            CompletableFuture<NotificationResponse> firstPush = new CompletableFuture<>();
            AtomicInteger pushCount = new AtomicInteger();
            session.subscribe("/user/queue/notifications", new StompFrameHandler() {
                @Override
                public Type getPayloadType(StompHeaders headers) {
                    return NotificationResponse.class;
                }

                @Override
                public void handleFrame(StompHeaders headers, Object payload) {
                    pushCount.incrementAndGet();
                    firstPush.complete((NotificationResponse) payload);
                }
            });
            TimeUnit.MILLISECONDS.sleep(400);

            notifications.claimStatusChanged(
                    claimantId,
                    claimId,
                    "WebSocket notification test item",
                    "UNDER_REVIEW",
                    "Review started by the desk.");
            notifications.claimStatusChanged(
                    claimantId,
                    claimId,
                    "WebSocket notification test item",
                    "UNDER_REVIEW",
                    "Review started by the desk.");

            NotificationResponse pushed = firstPush.get(10, TimeUnit.SECONDS);
            assertEquals("CLAIM_STATUS_CHANGED", pushed.eventType());
            TimeUnit.MILLISECONDS.sleep(600);
            assertEquals(1, pushCount.get());
            assertEquals(1, jdbc.queryForObject(
                    """
                    SELECT COUNT(*) FROM notifications
                    WHERE recipient_id = ? AND claim_id = ? AND event_type = 'CLAIM_STATUS_CHANGED'
                    """,
                    Integer.class,
                    claimantId,
                    claimId));
        } finally {
            session.disconnect();
            client.stop();
        }
    }

    @Test
    void handshakeWithoutTokenIsRejected() {
        WebSocketStompClient client = stompClient();
        try {
            assertThrows(ExecutionException.class, () -> client
                    .connectAsync("ws://127.0.0.1:" + port + "/api/v1/ws", new StompSessionHandlerAdapter() {})
                    .get(5, TimeUnit.SECONDS));
        } finally {
            client.stop();
        }
    }

    private WebSocketStompClient stompClient() {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new JacksonJsonMessageConverter());
        return client;
    }

    private StompSession connect(WebSocketStompClient client, String token) throws Exception {
        WebSocketHttpHeaders handshakeHeaders = new WebSocketHttpHeaders();
        handshakeHeaders.add("Authorization", "Bearer " + token);
        StompHeaders connectHeaders = new StompHeaders();
        connectHeaders.add("Authorization", "Bearer " + token);
        return client.connectAsync(
                        "ws://127.0.0.1:" + port + "/api/v1/ws",
                        handshakeHeaders,
                        connectHeaders,
                        new StompSessionHandlerAdapter() {})
                .get(10, TimeUnit.SECONDS);
    }

    private long createUser(String label, boolean administrator) {
        String email = emailPrefix + "-" + label + "@example.test";
        long userId = users.create(email, passwordEncoder.encode(PASSWORD), "WebSocket " + label);
        users.assignRole(userId, "USER", null);
        if (administrator) {
            users.assignRole(userId, "ADMIN", userId);
        }
        AuthUser user = users.findById(userId).orElseThrow();
        return user.userId();
    }
}
