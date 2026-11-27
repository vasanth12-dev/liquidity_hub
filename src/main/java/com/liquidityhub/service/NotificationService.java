package com.liquidityhub.service;

import com.liquidityhub.dto.request.CreateNotificationRequest;
import com.liquidityhub.dto.response.NotificationResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Notification operations. Read and state changes are always scoped to the
 * currently authenticated user.
 */
public interface NotificationService {

    NotificationResponse createNotification(CreateNotificationRequest request);

    Page<NotificationResponse> getMyNotifications(Pageable pageable);

    long getUnreadCount();

    void markAsRead(Long notificationId);

    void dismiss(Long notificationId);

    void markAllAsRead();
}
