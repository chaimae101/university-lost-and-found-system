package edu.university.lostfound.notifications;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class NotificationPushService {

    private static final Logger log = LoggerFactory.getLogger(NotificationPushService.class);

    private final SimpMessagingTemplate messaging;

    public NotificationPushService(SimpMessagingTemplate messaging) {
        this.messaging = messaging;
    }

    public void publishAfterCommit(long recipientId, NotificationResponse notification) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    push(recipientId, notification);
                }
            });
            return;
        }
        push(recipientId, notification);
    }

    private void push(long recipientId, NotificationResponse notification) {
        try {
            messaging.convertAndSendToUser(
                    Long.toString(recipientId),
                    "/queue/notifications",
                    notification);
        } catch (RuntimeException exception) {
            // A live connection is optional; the persisted inbox is authoritative.
            log.warn("Could not push notification {} to user {}", notification.notificationId(), recipientId, exception);
        }
    }
}
