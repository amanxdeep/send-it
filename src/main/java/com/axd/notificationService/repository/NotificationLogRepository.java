package com.axd.notificationService.repository;

import com.axd.notificationService.model.entity.NotificationLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface NotificationLogRepository extends JpaRepository<NotificationLog, Long> {
    List<NotificationLog> findByUserId(Long userId);
    Optional<NotificationLog> findByRequestId(String requestId);
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update NotificationLog notification
            set notification.state = 'PENDING',
                notification.provider = null,
                notification.providerNotificationId = null,
                notification.errorMessage = null
            where notification.requestId = :requestId
              and notification.state = 'FAILURE'
            """)
    int reclaimFailure(@Param("requestId") String requestId);
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update NotificationLog notification
            set notification.updatedAt = :reclaimedAt,
                notification.provider = null,
                notification.providerNotificationId = null,
                notification.errorMessage = null
            where notification.requestId = :requestId
              and notification.state = 'PENDING'
              and notification.updatedAt < :staleBefore
            """)
    int reclaimStalePending(@Param("requestId") String requestId,
                            @Param("staleBefore") LocalDateTime staleBefore,
                            @Param("reclaimedAt") LocalDateTime reclaimedAt);
    Optional<NotificationLog> findByNotificationId(String notificationId);
    List<NotificationLog> findByType(String type);
    List<NotificationLog> findByState(String state);
    List<NotificationLog> findByChannel(String channel);
    List<NotificationLog> findByProvider(String provider);
    List<NotificationLog> findByChannelAndState(String channel, String state);
    List<NotificationLog> findByChannelAndProvider(String channel, String provider);
}