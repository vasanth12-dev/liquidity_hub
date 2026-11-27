package com.liquidityhub.service.impl;

import com.liquidityhub.audit.AuditService;
import com.liquidityhub.constants.AuditAction;
import com.liquidityhub.dto.request.CreateNotificationRequest;
import com.liquidityhub.dto.response.NotificationResponse;
import com.liquidityhub.entity.Notification;
import com.liquidityhub.entity.User;
import com.liquidityhub.entity.enums.NotificationStatus;
import com.liquidityhub.exception.ResourceNotFoundException;
import com.liquidityhub.exception.UnauthorizedOperationException;
import com.liquidityhub.mapper.NotificationMapper;
import com.liquidityhub.repository.NotificationRepository;
import com.liquidityhub.repository.UserRepository;
import com.liquidityhub.service.NotificationService;
import com.liquidityhub.util.SecurityUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Notification management. All read and mutate operations are scoped to the
 * authenticated user; cross-user access is rejected.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private static final String NOTIFICATION_TYPE = "NOTIFICATION";

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final NotificationMapper notificationMapper;
    private final AuditService auditService;

    @Override
    @Transactional
    public NotificationResponse createNotification(CreateNotificationRequest request) {
        User recipient = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", request.getUserId()));

        Notification notification = Notification.builder()
                .user(recipient)
                .title(request.getTitle())
                .message(request.getMessage())
                .category(request.getCategory())
                .priority(request.getPriority())
                .status(NotificationStatus.UNREAD)
                .build();

        Notification saved = notificationRepository.save(notification);
        log.info("Notification {} created for user {}", saved.getNotificationId(), recipient.getUserId());
        auditService.logSuccess(SecurityUtil.getCurrentUserId(), SecurityUtil.getCurrentUserEmail(),
                AuditAction.NOTIFICATION_CREATED, NOTIFICATION_TYPE, saved.getNotificationId(),
                SecurityUtil.getClientIp());
        return notificationMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<NotificationResponse> getMyNotifications(Pageable pageable) {
        return notificationRepository.findByUser_UserId(SecurityUtil.getCurrentUserId(), pageable)
                .map(notificationMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public long getUnreadCount() {
        return notificationRepository.countByUser_UserIdAndStatus(
                SecurityUtil.getCurrentUserId(), NotificationStatus.UNREAD);
    }

    @Override
    @Transactional
    public void markAsRead(Long notificationId) {
        Notification notification = findOwnedOrThrow(notificationId);
        notification.setStatus(NotificationStatus.READ);
        notificationRepository.save(notification);
        log.info("Notification {} marked read by user {}", notificationId, SecurityUtil.getCurrentUserId());
    }

    @Override
    @Transactional
    public void dismiss(Long notificationId) {
        Notification notification = findOwnedOrThrow(notificationId);
        notification.setStatus(NotificationStatus.DISMISSED);
        notificationRepository.save(notification);
        log.info("Notification {} dismissed by user {}", notificationId, SecurityUtil.getCurrentUserId());
    }

    @Override
    @Transactional
    public void markAllAsRead() {
        Long currentUserId = SecurityUtil.getCurrentUserId();
        List<Notification> unread = notificationRepository.findByUser_UserIdAndStatus(
                currentUserId, NotificationStatus.UNREAD);
        for (Notification notification : unread) {
            notification.setStatus(NotificationStatus.READ);
        }
        notificationRepository.saveAll(unread);
        log.info("{} notifications marked read for user {}", unread.size(), currentUserId);
    }

    private Notification findOwnedOrThrow(Long notificationId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification", "id", notificationId));
        Long currentUserId = SecurityUtil.getCurrentUserId();
        if (notification.getUser() == null || !notification.getUser().getUserId().equals(currentUserId)) {
            throw new UnauthorizedOperationException("Notification does not belong to the current user");
        }
        return notification;
    }
}
