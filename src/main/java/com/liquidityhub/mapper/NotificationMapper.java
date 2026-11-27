package com.liquidityhub.mapper;

import com.liquidityhub.dto.response.NotificationResponse;
import com.liquidityhub.entity.Notification;
import org.springframework.stereotype.Component;

/**
 * Manual mapper between {@link Notification} and its response DTO.
 */
@Component
public class NotificationMapper {

    public NotificationResponse toResponse(Notification notification) {
        if (notification == null) {
            return null;
        }
        return NotificationResponse.builder()
                .notificationId(notification.getNotificationId())
                .userId(notification.getUser() != null ? notification.getUser().getUserId() : null)
                .title(notification.getTitle())
                .message(notification.getMessage())
                .category(notification.getCategory())
                .priority(notification.getPriority())
                .status(notification.getStatus())
                .createdAt(notification.getCreatedAt())
                .updatedAt(notification.getUpdatedAt())
                .build();
    }
}
