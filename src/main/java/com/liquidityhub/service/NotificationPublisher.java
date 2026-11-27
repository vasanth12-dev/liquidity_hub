package com.liquidityhub.service;

import com.liquidityhub.entity.Notification;
import com.liquidityhub.entity.User;
import com.liquidityhub.entity.enums.NotificationCategory;
import com.liquidityhub.entity.enums.NotificationPriority;
import com.liquidityhub.entity.enums.NotificationStatus;
import com.liquidityhub.repository.NotificationRepository;
import com.liquidityhub.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Publishes system-generated notifications (alerts) asynchronously. Modelled on
 * the audit subsystem: it runs on a separate thread and swallows any failure,
 * so raising an alert can never roll back or break the business operation that
 * triggered it.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationPublisher {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    /**
     * Creates an UNREAD notification for the given recipient. Never throws.
     */
    @Async
    @Transactional
    public void notifyUser(Long userId, String title, String message,
                           NotificationCategory category, NotificationPriority priority) {
        if (userId == null) {
            return;
        }
        try {
            User recipient = userRepository.findById(userId).orElse(null);
            if (recipient == null) {
                log.warn("Skipping notification: recipient user {} not found", userId);
                return;
            }
            Notification notification = Notification.builder()
                    .user(recipient)
                    .title(title)
                    .message(message)
                    .category(category)
                    .priority(priority)
                    .status(NotificationStatus.UNREAD)
                    .build();
            notificationRepository.save(notification);
            log.info("Notification published to user {}: {}", userId, title);
        } catch (Exception ex) {
            log.error("Failed to publish notification to user {} (suppressed): {}", userId, ex.getMessage());
        }
    }
}
