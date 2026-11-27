package com.axd.notificationService.service;

import com.axd.notificationService.enums.NotificationRequestStatus;
import com.axd.notificationService.model.dto.request.NotificationRequest;
import com.axd.notificationService.model.dto.response.NotificationSendResult;
import com.axd.notificationService.model.entity.NotificationLog;
import com.axd.notificationService.repository.NotificationLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class NotificationRequestStateService {

    private final NotificationLogRepository notificationLogRepository;

    @Transactional
    public void createPending(NotificationRequest request, String notificationId) {
        NotificationLog notificationLog = new NotificationLog();
        notificationLog.setRequestId(request.getRequestId());
        notificationLog.setNotificationId(notificationId);
        notificationLog.setUserId(request.getUserId());
        notificationLog.setType(request.getType() == null ? null : request.getType().name());
        notificationLog.setChannel(request.getChannel().name());
        notificationLog.setState(NotificationRequestStatus.PENDING.name());
        notificationLogRepository.saveAndFlush(notificationLog);
    }

    @Transactional
    public int reclaimFailure(String requestId) {
        return notificationLogRepository.reclaimFailure(requestId);
    }

    @Transactional
    public int reclaimStalePending(String requestId, LocalDateTime staleBefore, LocalDateTime reclaimedAt) {
        return notificationLogRepository.reclaimStalePending(requestId, staleBefore, reclaimedAt);
    }

    @Transactional
    public void complete(String notificationId, NotificationSendResult result) {
        NotificationLog notificationLog = notificationLogRepository.findByNotificationId(notificationId)
                .orElseThrow(() -> new IllegalStateException("Claimed notification was not found"));
        notificationLog.setState(result.getStatus().name());
        notificationLog.setProvider(result.getProvider() == null ? null : result.getProvider().name());
        notificationLog.setProviderNotificationId(result.getExternalId());
        notificationLog.setErrorMessage(result.getErrorMessage());
        notificationLogRepository.save(notificationLog);
    }

    @Transactional
    public void recoverSuccess(String notificationId, String provider, String providerNotificationId) {
        NotificationLog notificationLog = notificationLogRepository.findByNotificationId(notificationId)
                .orElseThrow(() -> new IllegalStateException("Claimed notification was not found"));
        notificationLog.setState(NotificationRequestStatus.SUCCESS.name());
        notificationLog.setProvider(provider);
        notificationLog.setProviderNotificationId(providerNotificationId);
        notificationLog.setErrorMessage(null);
        notificationLogRepository.save(notificationLog);
    }
}
