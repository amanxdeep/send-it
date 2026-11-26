package com.axd.notificationService.service;

import com.axd.notificationService.channel.NotificationChannelService;
import com.axd.notificationService.enums.NotificationChannel;
import com.axd.notificationService.enums.NotificationRequestStatus;
import com.axd.notificationService.exceptions.ResourceNotFoundException;
import com.axd.notificationService.exceptions.ValidationException;
import com.axd.notificationService.factory.ChannelFactory;
import com.axd.notificationService.model.dto.request.NotificationRequest;
import com.axd.notificationService.model.dto.response.NotificationResponse;
import com.axd.notificationService.model.dto.response.NotificationSendResult;
import com.axd.notificationService.model.dto.response.NotificationStatus;
import com.axd.notificationService.model.dto.response.UserNotification;
import com.axd.notificationService.model.dto.response.UserNotificationItem;
import com.axd.notificationService.model.entity.NotificationLog;

import com.axd.notificationService.repository.NotificationLogRepository;
import com.axd.notificationService.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.util.ObjectUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationLogRepository notificationLogRepository;
    private final UserRepository userRepository;
    private final ChannelFactory channelFactory;
    private final NotificationLogService notificationLogService;

    /**
     * Enqueue notification request to Kafka topic.
     * it checks if the notification request is already processed or not
     */
    public NotificationResponse enqueueNotification(NotificationRequest request) {

        NotificationResponse existingLog = isAlreadyProcessed(request);
        if (!ObjectUtils.isEmpty(existingLog)) {
            return existingLog;
        }
        return sendNotificationDirectly(request);
    }

    public NotificationResponse sendNotificationDirectly(NotificationRequest request) {
        try {
            NotificationChannel channel = determineChannel(request);

            NotificationChannelService channelService = channelFactory.getChannel(channel);
            NotificationSendResult result = channelService.send(request);

            // Log the notification attempt
            String notificationId = UUID.randomUUID().toString();
            if (loggableEvent(result))
                notificationLogService.logNotification(request, result, notificationId, channel);

            return new NotificationResponse(notificationId, result.getStatus().toString());

        } catch (Exception ex) {
            log.error("Exception occurred while sending notifictication ", ex.getMessage());
            return new NotificationResponse(null, NotificationRequestStatus.FAILURE.toString());
        }
    }

    private NotificationChannel determineChannel(NotificationRequest request) {
        if (request.getChannel() == null) {
            throw new ValidationException("Notification channel must be specified in the request");
        }
        return request.getChannel();
    }

    private NotificationResponse isAlreadyProcessed(NotificationRequest request) {
        Optional<NotificationLog> notificationLogOptional = notificationLogRepository.findByRequestId(request.getRequestId());
        if (notificationLogOptional.isPresent()) {
            NotificationLog existingLog = notificationLogOptional.get();
            return new NotificationResponse(existingLog.getNotificationId(), existingLog.getState());
        }
        return null;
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

    private boolean loggableEvent(NotificationSendResult result) {
        return !NotificationRequestStatus.FAILURE.equals(result.getStatus());
    }

}
