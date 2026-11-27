package com.axd.notificationService.service;

import com.axd.notificationService.channel.NotificationChannelService;
import com.axd.notificationService.enums.NotificationChannel;
import com.axd.notificationService.enums.NotificationRequestStatus;
import com.axd.notificationService.exceptions.NotificationDeliveryException;
import com.axd.notificationService.exceptions.NotificationInProgressException;
import com.axd.notificationService.exceptions.ResourceNotFoundException;
import com.axd.notificationService.exceptions.ValidationException;
import com.axd.notificationService.factory.ChannelFactory;
import com.axd.notificationService.model.dto.request.NotificationRequest;
import com.axd.notificationService.model.dto.response.NotificationResponse;
import com.axd.notificationService.model.dto.response.NotificationSendResult;
import com.axd.notificationService.model.dto.response.NotificationStatus;
import com.axd.notificationService.model.dto.response.UserNotification;
import com.axd.notificationService.model.dto.response.UserNotificationItem;
import com.axd.notificationService.model.entity.NotificationAttempt;
import com.axd.notificationService.model.entity.NotificationLog;

import com.axd.notificationService.repository.NotificationAttemptRepository;
import com.axd.notificationService.repository.NotificationLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.beans.factory.annotation.Value;

import java.util.List;
import java.time.LocalDateTime;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationLogRepository notificationLogRepository;
    private final NotificationAttemptRepository notificationAttemptRepository;
    private final ChannelFactory channelFactory;
    private final NotificationRequestStateService notificationRequestStateService;

    @Value("${notification.pending-timeout-seconds:300}")
    private long pendingTimeoutSeconds;

    /**
     * Claim the request before calling a provider, then persist its result separately.
     */
    public NotificationResponse enqueueNotification(NotificationRequest request) {
        if (request == null || request.getRequestId() == null || request.getRequestId().isBlank()) {
            throw new ValidationException("Request ID must be specified for notification deduplication");
        }

        NotificationChannel channel = determineChannel(request);
        String notificationId = UUID.randomUUID().toString();
        try {
            notificationRequestStateService.createPending(request, notificationId);
        } catch (DataIntegrityViolationException duplicateKeyException) {
            NotificationLog existingLog = notificationLogRepository.findByRequestId(request.getRequestId())
                    .orElseThrow(() -> duplicateKeyException);
            if (NotificationRequestStatus.FAILURE.name().equals(existingLog.getState())) {
                int reclaimed = notificationRequestStateService.reclaimFailure(request.getRequestId());
                existingLog = notificationLogRepository.findByRequestId(request.getRequestId())
                        .orElseThrow(() -> new IllegalStateException("Claimed notification was not found"));
                if (reclaimed == 0) {
                    if (NotificationRequestStatus.SUCCESS.name().equals(existingLog.getState())) {
                        return existingResponse(existingLog);
                    }
                    throw new NotificationInProgressException(existingLog.getNotificationId());
                }
            } else if (NotificationRequestStatus.SUCCESS.name().equals(existingLog.getState())) {
                return existingResponse(existingLog);
            } else if (NotificationRequestStatus.PENDING.name().equals(existingLog.getState())) {
                LocalDateTime reclaimedAt = LocalDateTime.now();
                int reclaimed = notificationRequestStateService.reclaimStalePending(
                        request.getRequestId(),
                        reclaimedAt.minusSeconds(pendingTimeoutSeconds),
                        reclaimedAt);
                existingLog = notificationLogRepository.findByRequestId(request.getRequestId())
                        .orElseThrow(() -> new IllegalStateException("Claimed notification was not found"));
                if (reclaimed > 0) {
                    NotificationAttempt successfulAttempt = notificationAttemptRepository
                            .findFirstByNotificationIdAndResultOrderByCreatedAtDesc(
                                    existingLog.getNotificationId(), NotificationRequestStatus.SUCCESS.name())
                            .orElse(null);
                    if (successfulAttempt != null) {
                        notificationRequestStateService.recoverSuccess(
                                existingLog.getNotificationId(),
                                successfulAttempt.getProvider(),
                                successfulAttempt.getProviderNotificationId());
                        return new NotificationResponse(
                                existingLog.getNotificationId(), NotificationRequestStatus.SUCCESS.name());
                    }
                }
                if (reclaimed == 0) {
                    if (NotificationRequestStatus.SUCCESS.name().equals(existingLog.getState())) {
                        return existingResponse(existingLog);
                    }
                    if (NotificationRequestStatus.FAILURE.name().equals(existingLog.getState())) {
                        int failureReclaimed = notificationRequestStateService.reclaimFailure(request.getRequestId());
                        existingLog = notificationLogRepository.findByRequestId(request.getRequestId())
                                .orElseThrow(() -> new IllegalStateException("Claimed notification was not found"));
                        if (failureReclaimed == 0) {
                            if (NotificationRequestStatus.SUCCESS.name().equals(existingLog.getState())) {
                                return existingResponse(existingLog);
                            }
                            throw new NotificationInProgressException(existingLog.getNotificationId());
                        }
                    } else {
                        throw new NotificationInProgressException(existingLog.getNotificationId());
                    }
                }
                notificationId = existingLog.getNotificationId();
            } else {
                throw new NotificationInProgressException(existingLog.getNotificationId());
            }
            if (!NotificationRequestStatus.FAILURE.name().equals(existingLog.getState())) {
                notificationId = existingLog.getNotificationId();
            }
        }

        NotificationChannelService channelService = channelFactory.getChannel(channel);
        if (channelService == null) {
            NotificationSendResult failure = new NotificationSendResult()
                    .setStatus(NotificationRequestStatus.FAILURE)
                    .setErrorMessage("No service is registered for the requested channel");
            notificationRequestStateService.complete(notificationId, failure);
            throw new NotificationDeliveryException(notificationId);
        }

        NotificationSendResult result;
        try {
            result = channelService.send(request, notificationId);
        } catch (RuntimeException exception) {
            log.error("Exception occurred while sending notification", exception);
            result = new NotificationSendResult()
                    .setStatus(NotificationRequestStatus.FAILURE)
                    .setErrorMessage(exception.getMessage());
        }

        if (result == null || result.getStatus() == null) {
            result = new NotificationSendResult()
                    .setStatus(NotificationRequestStatus.FAILURE)
                    .setErrorMessage("Provider returned no result status");
        }

        try {
            notificationRequestStateService.complete(notificationId, result);
        } catch (RuntimeException statePersistenceFailure) {
            log.error("Failed to persist final notification state; notificationId={} provider={} requestId={}",
                    notificationId, result.getProvider(), request.getRequestId(), statePersistenceFailure);
        }
        if (result.getStatus() != NotificationRequestStatus.SUCCESS) {
            throw new NotificationDeliveryException(notificationId);
        }
        return new NotificationResponse(notificationId, result.getStatus().name());
    }

    private NotificationChannel determineChannel(NotificationRequest request) {
        if (request.getChannel() == null) {
            throw new ValidationException("Notification channel must be specified in the request");
        }
        return request.getChannel();
    }

    private NotificationResponse existingResponse(NotificationLog notificationLog) {
        return new NotificationResponse(notificationLog.getNotificationId(), notificationLog.getState());
    }


    /**
     * Retrieve user’s recent notifications from DB.
     */
    public UserNotification getUserNotifications(Long userId) {
        List<UserNotificationItem> notifications = notificationLogRepository.findByUserId(userId).stream()
                .map(this::toUserNotificationItem)
                .toList();
        return new UserNotification(userId, notifications);
    }

    private UserNotificationItem toUserNotificationItem(NotificationLog log) {
        return new UserNotificationItem(
                log.getId(),
                log.getNotificationId(),
                log.getChannel(),
                log.getProvider(),
                log.getState(),
                log.getCreatedAt()
        );
    }

    /**
     * Retrieve specific notification status.
     */
    public NotificationStatus getNotificationStatus(String notificationId) {
        NotificationLog notificationLog = notificationLogRepository.findByNotificationId(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Notification with notificationId " + notificationId + " does not exist"));
        return new NotificationStatus(notificationLog.getState());
    }

}
