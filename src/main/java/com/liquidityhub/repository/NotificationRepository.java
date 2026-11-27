package com.liquidityhub.repository;

import com.liquidityhub.entity.Notification;
import com.liquidityhub.entity.enums.NotificationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Data access for {@link Notification} aggregates.
 */
@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Page<Notification> findByUser_UserId(Long userId, Pageable pageable);

    long countByUser_UserIdAndStatus(Long userId, NotificationStatus status);

    List<Notification> findByUser_UserIdAndStatus(Long userId, NotificationStatus status);
}
