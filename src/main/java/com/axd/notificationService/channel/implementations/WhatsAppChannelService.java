package com.axd.notificationService.channel.implementations;

import com.axd.notificationService.channel.NotificationChannelService;
import com.axd.notificationService.enums.ErrorMessage;
import com.axd.notificationService.enums.LogContextKey;
import com.axd.notificationService.enums.NotificationChannel;
import com.axd.notificationService.enums.NotificationProvider;
import com.axd.notificationService.enums.NotificationRequestStatus;
import com.axd.notificationService.factory.ProviderFactory;
import com.axd.notificationService.model.ConfigKey;
import com.axd.notificationService.model.ProviderConfig;
import com.axd.notificationService.model.dto.request.NotificationRequest;
import com.axd.notificationService.model.dto.response.NotificationSendResult;
import com.axd.notificationService.provider.NotificationProviderService;


import com.axd.notificationService.service.ProviderSelectionService;
import com.axd.notificationService.service.NotificationAttemptService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.util.ObjectUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class WhatsAppChannelService implements NotificationChannelService {

    private final ProviderFactory providerFactory;
    private final ProviderSelectionService providerSelectionService;
    private final NotificationAttemptService notificationAttemptService;

    @Override
    public NotificationSendResult send(NotificationRequest request, String notificationId) {
        MDC.put(LogContextKey.CHANNEL.name(), getChannelType().name());
        
        log.info("Processing email notification request.");

        List<ProviderConfig> providers = providerSelectionService.getProviders(getConfigKey());

        if (providers.isEmpty()) {
            log.error("No email providers configured");
            return new NotificationSendResult()
                .setStatus(NotificationRequestStatus.FAILURE)
                .setErrorMessage(ErrorMessage.PROVIDER_NOT_AVAILABLE.getMessage());
        }

        return sendWithFallback(request, notificationId, providers);
    }

    private NotificationSendResult sendWithFallback(NotificationRequest request, String notificationId,
                                                     List<ProviderConfig> providers) {
        log.debug("Available email providers: {} providers found", providers.size());

        NotificationSendResult lastFailure = null;
        for (ProviderConfig providerConfig : providers) {
            NotificationProvider provider = providerConfig.getProvider();

            MDC.put(LogContextKey.PROVIDER.name(), provider.name());

            log.debug("Attempting to send with provider rank: {}", provider.name(), providerConfig.getRank());
            
            NotificationProviderService providerService = providerFactory
                    .getProviderService(getChannelType(), provider);

            NotificationSendResult result;
            try {
                if (ObjectUtils.isEmpty(providerService)) {
                    log.warn("Provider is not available or not found");
                    result = failedAttempt(provider, "Provider is not registered");
                } else if (!providerService.isAvailable()) {
                    log.warn("Provider is not available or not found");
                    result = failedAttempt(provider, "Provider is not available");
                } else {
                    log.debug("Provider is available, attempting to send");
                    result = providerService.send(request);
                }
            } catch (RuntimeException exception) {
                log.error("Provider threw while sending WhatsApp message", exception);
                result = failedAttempt(provider, exception.getMessage());
            }

            if (result == null) {
                result = failedAttempt(provider, "Provider returned no result");
            }
            if (result.getProvider() == null) {
                result.setProvider(provider);
            }
            if (result.getStatus() == null) {
                result.setStatus(NotificationRequestStatus.FAILURE)
                        .setErrorMessage("Provider returned no result status");
            }
            notificationAttemptService.record(notificationId, provider.name(), result.getStatus(),
                    result.getExternalId(), result.getErrorMessage());

            if (result.getStatus() == NotificationRequestStatus.SUCCESS) {
                log.info("Notification sent successfully");
                return result;
            }

            lastFailure = result;
            log.warn("Provider failed to send WhatsApp message, trying next provider. Error: {}", result.getErrorMessage());
        }

        log.error("All email providers failed. Unable to send notification");
        return lastFailure != null ? lastFailure : failedAttempt(null, ErrorMessage.PROVIDER_NOT_AVAILABLE.getMessage());
    }

    private NotificationSendResult failedAttempt(NotificationProvider provider, String errorMessage) {
        return new NotificationSendResult()
                .setProvider(provider)
                .setStatus(NotificationRequestStatus.FAILURE)
                .setErrorMessage(errorMessage);
    }

    @Override
    public NotificationChannel getChannelType() {
        return NotificationChannel.WHATSAPP;
    }

    @Override
    public ConfigKey getConfigKey() {
        return ConfigKey.WHATSAPP_PROVIDER_CONFIG;
    }
}
