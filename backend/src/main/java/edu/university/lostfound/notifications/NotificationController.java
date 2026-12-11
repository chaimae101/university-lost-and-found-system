package edu.university.lostfound.notifications;

import edu.university.lostfound.auth.AuthApiException;
import edu.university.lostfound.reports.ReportPage;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public ReportPage<NotificationResponse> listMine(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return notifications.listMine(userId(jwt), unreadOnly, page, size);
    }

    @GetMapping("/unread-count")
    public NotificationUnreadCountResponse unreadCount(@AuthenticationPrincipal Jwt jwt) {
        return new NotificationUnreadCountResponse(notifications.unreadCount(userId(jwt)));
    }

    @GetMapping("/{notificationId}")
    public NotificationResponse getMine(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long notificationId) {
        return notifications.getMine(notificationId, userId(jwt));
    }

    @PatchMapping("/{notificationId}/read")
    public NotificationResponse markRead(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long notificationId) {
        return notifications.markRead(notificationId, userId(jwt));
    }

    @PostMapping("/read-all")
    public NotificationReadAllResponse markAllRead(@AuthenticationPrincipal Jwt jwt) {
        return new NotificationReadAllResponse(notifications.markAllRead(userId(jwt)));
    }

    private long userId(Jwt jwt) {
        try {
            return Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException exception) {
            throw new AuthApiException(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "Authentication is required.");
        }
    }
}
