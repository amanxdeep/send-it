package com.axd.notificationService;

import com.axd.notificationService.channel.implementations.SmsChannelService;
import com.axd.notificationService.enums.NotificationChannel;
import com.axd.notificationService.enums.NotificationProvider;
import com.axd.notificationService.enums.NotificationRequestStatus;
import com.axd.notificationService.enums.NotificationType;
import com.axd.notificationService.exceptions.NotificationDeliveryException;
import com.axd.notificationService.exceptions.NotificationInProgressException;
import com.axd.notificationService.factory.ChannelFactory;
import com.axd.notificationService.factory.ProviderFactory;
import com.axd.notificationService.model.ConfigKey;
import com.axd.notificationService.model.ProviderConfig;
import com.axd.notificationService.model.dto.request.NotificationRequest;
import com.axd.notificationService.model.dto.response.NotificationResponse;
import com.axd.notificationService.model.dto.response.NotificationSendResult;
import com.axd.notificationService.model.entity.NotificationAttempt;
import com.axd.notificationService.model.entity.NotificationLog;
import com.axd.notificationService.provider.NotificationProviderService;
import com.axd.notificationService.repository.NotificationAttemptRepository;
import com.axd.notificationService.repository.NotificationLogRepository;
import com.axd.notificationService.service.NotificationService;
import com.axd.notificationService.service.ProviderSelectionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class NotificationServiceApplicationTests {

    @Autowired
    private NotificationService notificationService;
    @Autowired
    private NotificationLogRepository notificationLogRepository;
    @Autowired
    private NotificationAttemptRepository notificationAttemptRepository;
    @Autowired
    private SmsChannelService smsChannelService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private ChannelFactory channelFactory;
    @MockitoBean
    private ProviderFactory providerFactory;
    @MockitoBean
    private ProviderSelectionService providerSelectionService;

    @BeforeEach
    void clearNotificationData() {
        notificationAttemptRepository.deleteAll();
        notificationLogRepository.deleteAll();
    }

	@Test
	void contextLoads() {
	}

    @Test
    void smsFailoverRecordsEachAttemptAndPersistsSuccess() {
        NotificationProviderService firstProvider = mockProvider(NotificationProvider.TWILIO_SMS);
        NotificationProviderService secondProvider = mockProvider(NotificationProvider.AWS_SNS);
        when(firstProvider.isAvailable()).thenReturn(true);
        when(secondProvider.isAvailable()).thenReturn(true);
        when(firstProvider.send(any())).thenReturn(result(NotificationProvider.TWILIO_SMS,
                NotificationRequestStatus.FAILURE, "Twilio failed"));
        when(secondProvider.send(any())).thenReturn(result(NotificationProvider.AWS_SNS,
                NotificationRequestStatus.SUCCESS, null));
        configureSmsProviders(firstProvider, secondProvider);

        NotificationResponse response = notificationService.enqueueNotification(request("failover"));

        assertEquals(NotificationRequestStatus.SUCCESS.name(), response.getStatus());
        NotificationLog log = notificationLogRepository.findByRequestId("failover").orElseThrow();
        assertEquals(NotificationRequestStatus.SUCCESS.name(), log.getState());
        assertEquals(NotificationProvider.AWS_SNS.name(), log.getProvider());
        List<NotificationAttempt> attempts = notificationAttemptRepository.findAll();
        assertEquals(2, attempts.size());
        assertEquals(NotificationProvider.TWILIO_SMS.name(), attempts.get(0).getProvider());
        assertEquals(NotificationRequestStatus.FAILURE.name(), attempts.get(0).getResult());
        assertEquals(NotificationProvider.AWS_SNS.name(), attempts.get(1).getProvider());
        assertEquals(NotificationRequestStatus.SUCCESS.name(), attempts.get(1).getResult());
    }

    @Test
    void failedRequestCanBeRetriedWithSameRequestId() {
        NotificationProviderService firstProvider = mockProvider(NotificationProvider.TWILIO_SMS);
        NotificationProviderService secondProvider = mockProvider(NotificationProvider.AWS_SNS);
        when(firstProvider.isAvailable()).thenReturn(true);
        when(secondProvider.isAvailable()).thenReturn(true);
        when(firstProvider.send(any()))
                .thenReturn(result(NotificationProvider.TWILIO_SMS, NotificationRequestStatus.FAILURE, "Twilio failed"))
                .thenReturn(result(NotificationProvider.TWILIO_SMS, NotificationRequestStatus.SUCCESS, null));
        when(secondProvider.send(any())).thenReturn(
                result(NotificationProvider.AWS_SNS, NotificationRequestStatus.FAILURE, "SNS failed"));
        configureSmsProviders(firstProvider, secondProvider);

        assertThrows(NotificationDeliveryException.class,
                () -> notificationService.enqueueNotification(request("retry")));
        NotificationLog failedLog = notificationLogRepository.findByRequestId("retry").orElseThrow();
        assertEquals(NotificationRequestStatus.FAILURE.name(), failedLog.getState());
        String notificationId = failedLog.getNotificationId();

        NotificationResponse retry = notificationService.enqueueNotification(request("retry"));

        assertEquals(notificationId, retry.getId());
        assertEquals(NotificationRequestStatus.SUCCESS.name(), notificationLogRepository.findByRequestId("retry")
                .orElseThrow().getState());
        assertEquals(3, notificationAttemptRepository.findAll().size());
        verify(firstProvider, times(2)).send(any());
        verify(secondProvider).send(any());
    }

    @Test
    void sequentialDuplicateReturnsOriginalResultWithoutSendingAgain() {
        NotificationProviderService provider = mockProvider(NotificationProvider.TWILIO_SMS);
        when(provider.isAvailable()).thenReturn(true);
        when(provider.send(any())).thenReturn(result(NotificationProvider.TWILIO_SMS,
                NotificationRequestStatus.SUCCESS, null));
        configureSmsProviders(provider);

        NotificationResponse firstResponse = notificationService.enqueueNotification(request("sequential"));
        NotificationResponse duplicateResponse = notificationService.enqueueNotification(request("sequential"));

        assertEquals(firstResponse, duplicateResponse);
        verify(provider).send(any());
        assertEquals(1, notificationAttemptRepository.count());
    }

    @Test
    void freshPendingDuplicateReturnsConflictWithoutCallingProvider() {
        NotificationLog pending = new NotificationLog();
        pending.setRequestId("pending");
        pending.setNotificationId("notification-pending");
        pending.setState(NotificationRequestStatus.PENDING.name());
        notificationLogRepository.saveAndFlush(pending);

        NotificationInProgressException exception = assertThrows(NotificationInProgressException.class,
                () -> notificationService.enqueueNotification(request("pending")));

        assertEquals("notification-pending", exception.getNotificationId());
        verify(channelFactory, times(0)).getChannel(any());
    }

    @Test
    void stalePendingRequestIsReclaimedAndSent() {
        saveStalePending("stale");
        saveAttempt("notification-stale", NotificationProvider.TWILIO_SMS,
                NotificationRequestStatus.FAILURE, null);
        NotificationProviderService provider = mockProvider(NotificationProvider.TWILIO_SMS);
        when(provider.isAvailable()).thenReturn(true);
        when(provider.send(any())).thenReturn(result(NotificationProvider.TWILIO_SMS,
                NotificationRequestStatus.SUCCESS, null));
        configureSmsProviders(provider);

        NotificationResponse response = notificationService.enqueueNotification(request("stale"));

        assertEquals("notification-stale", response.getId());
        assertEquals(NotificationRequestStatus.SUCCESS.name(),
                notificationLogRepository.findByRequestId("stale").orElseThrow().getState());
        verify(provider).send(any());
    }

    @Test
    void stalePendingWithSuccessfulAttemptRecoversWithoutCallingProvider() {
        saveStalePending("stale-success");
        saveAttempt("notification-stale-success", NotificationProvider.AWS_SNS,
                NotificationRequestStatus.SUCCESS, "provider-message-123");

        NotificationResponse response = notificationService.enqueueNotification(request("stale-success"));

        assertEquals("notification-stale-success", response.getId());
        assertEquals(NotificationRequestStatus.SUCCESS.name(), response.getStatus());
        NotificationLog recovered = notificationLogRepository.findByRequestId("stale-success").orElseThrow();
        assertEquals(NotificationRequestStatus.SUCCESS.name(), recovered.getState());
        assertEquals(NotificationProvider.AWS_SNS.name(), recovered.getProvider());
        assertEquals("provider-message-123", recovered.getProviderNotificationId());
        verify(channelFactory, times(0)).getChannel(any());
    }

    @Test
    void concurrentDuplicateCallsProviderExactlyOnce() throws Exception {
        NotificationProviderService provider = mockProvider(NotificationProvider.TWILIO_SMS);
        when(provider.isAvailable()).thenReturn(true);
        AtomicInteger sendCount = new AtomicInteger();
        CountDownLatch providerStarted = new CountDownLatch(1);
        CountDownLatch releaseProvider = new CountDownLatch(1);
        when(provider.send(any())).thenAnswer(invocation -> {
            sendCount.incrementAndGet();
            providerStarted.countDown();
            if (!releaseProvider.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting to release provider");
            }
            return result(NotificationProvider.TWILIO_SMS, NotificationRequestStatus.SUCCESS, null);
        });
        configureSmsProviders(provider);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<NotificationResponse> firstCall = executor.submit(
                    () -> notificationService.enqueueNotification(request("concurrent")));
            assertTrue(providerStarted.await(10, TimeUnit.SECONDS));

            Future<NotificationInProgressException> duplicateCall = executor.submit(() -> assertThrows(
                    NotificationInProgressException.class,
                    () -> notificationService.enqueueNotification(request("concurrent"))));
            NotificationInProgressException conflict = duplicateCall.get(10, TimeUnit.SECONDS);
            releaseProvider.countDown();

            NotificationResponse response = firstCall.get(10, TimeUnit.SECONDS);
            assertNotNull(conflict.getNotificationId());
            assertEquals(response.getId(), conflict.getNotificationId());
            assertEquals(1, sendCount.get());
            assertEquals(NotificationRequestStatus.SUCCESS.name(),
                    notificationLogRepository.findByRequestId("concurrent").orElseThrow().getState());
        } finally {
            releaseProvider.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentStalePendingReclaimersSendOnlyOnce() throws Exception {
        saveStalePending("concurrent-stale");
        NotificationProviderService provider = mockProvider(NotificationProvider.TWILIO_SMS);
        when(provider.isAvailable()).thenReturn(true);
        AtomicInteger sendCount = new AtomicInteger();
        CountDownLatch providerStarted = new CountDownLatch(1);
        CountDownLatch releaseProvider = new CountDownLatch(1);
        when(provider.send(any())).thenAnswer(invocation -> {
            sendCount.incrementAndGet();
            providerStarted.countDown();
            if (!releaseProvider.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting to release provider");
            }
            return result(NotificationProvider.TWILIO_SMS, NotificationRequestStatus.SUCCESS, null);
        });
        configureSmsProviders(provider);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<NotificationResponse> owner = executor.submit(
                    () -> notificationService.enqueueNotification(request("concurrent-stale")));
            assertTrue(providerStarted.await(10, TimeUnit.SECONDS));

            Future<NotificationInProgressException> concurrentReclaimer = executor.submit(() -> assertThrows(
                    NotificationInProgressException.class,
                    () -> notificationService.enqueueNotification(request("concurrent-stale"))));
            NotificationInProgressException conflict = concurrentReclaimer.get(10, TimeUnit.SECONDS);
            releaseProvider.countDown();

            NotificationResponse response = owner.get(10, TimeUnit.SECONDS);
            assertEquals(response.getId(), conflict.getNotificationId());
            assertEquals(1, sendCount.get());
            assertEquals(NotificationRequestStatus.SUCCESS.name(),
                    notificationLogRepository.findByRequestId("concurrent-stale").orElseThrow().getState());
        } finally {
            releaseProvider.countDown();
            executor.shutdownNow();
        }
    }

    private void saveStalePending(String requestId) {
        NotificationLog pending = new NotificationLog();
        pending.setRequestId(requestId);
        pending.setNotificationId("notification-" + requestId);
        pending.setState(NotificationRequestStatus.PENDING.name());
        notificationLogRepository.saveAndFlush(pending);
        jdbcTemplate.update("UPDATE notification_log SET updated_at = ? WHERE request_id = ?",
                Timestamp.valueOf(LocalDateTime.now().minusMinutes(10)), requestId);
    }

    private void saveAttempt(String notificationId, NotificationProvider provider,
                             NotificationRequestStatus status, String providerNotificationId) {
        NotificationAttempt attempt = new NotificationAttempt();
        attempt.setNotificationId(notificationId);
        attempt.setProvider(provider.name());
        attempt.setResult(status.name());
        attempt.setProviderNotificationId(providerNotificationId);
        notificationAttemptRepository.saveAndFlush(attempt);
    }

    private void configureSmsProviders(NotificationProviderService... providers) {
        when(channelFactory.getChannel(NotificationChannel.SMS)).thenReturn(smsChannelService);
        List<ProviderConfig> configs = java.util.Arrays.stream(providers)
                .map(provider -> new ProviderConfig(provider.getProviderType(), true,
                        provider.getProviderType() == NotificationProvider.TWILIO_SMS ? 1 : 2))
                .toList();
        when(providerSelectionService.getProviders(ConfigKey.SMS_PROVIDER_CONFIG)).thenReturn(configs);
        for (NotificationProviderService provider : providers) {
            when(providerFactory.getProviderService(NotificationChannel.SMS, provider.getProviderType()))
                    .thenReturn(provider);
        }
    }

    private NotificationProviderService mockProvider(NotificationProvider provider) {
        NotificationProviderService providerService = mock(NotificationProviderService.class);
        when(providerService.getProviderType()).thenReturn(provider);
        return providerService;
    }

    private NotificationSendResult result(NotificationProvider provider, NotificationRequestStatus status,
                                           String errorMessage) {
        return new NotificationSendResult()
                .setProvider(provider)
                .setStatus(status)
                .setErrorMessage(errorMessage);
    }

    private NotificationRequest request(String requestId) {
        return new NotificationRequest(requestId, 42L, NotificationType.DIRECT_CONTENT, NotificationChannel.SMS,
                Map.of("receiverPhoneNumber", "+15555550100", "message", "test"));
    }
}
