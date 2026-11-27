package com.axd.notificationService.service;

import com.axd.notificationService.enums.NotificationRequestStatus;
import com.axd.notificationService.model.entity.NotificationAttempt;
import com.axd.notificationService.repository.NotificationAttemptRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationAttemptService {

    private final NotificationAttemptRepository notificationAttemptRepository;

    @Transactional
    public void record(String notificationId, String provider, NotificationRequestStatus result,
                       String providerNotificationId, String errorMessage) {
        NotificationAttempt attempt = new NotificationAttempt();
        attempt.setNotificationId(notificationId);
        attempt.setProvider(provider);
        attempt.setResult(result.name());
        attempt.setProviderNotificationId(providerNotificationId);
        attempt.setErrorMessage(errorMessage);
        notificationAttemptRepository.save(attempt);
    }
}
