package com.axd.notificationService.repository;

import com.axd.notificationService.model.entity.NotificationAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface NotificationAttemptRepository extends JpaRepository<NotificationAttempt, Long> {
    Optional<NotificationAttempt> findFirstByNotificationIdAndResultOrderByCreatedAtDesc(
            String notificationId, String result);
}
