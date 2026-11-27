package com.axd.notificationService.service;

import com.axd.notificationService.channel.NotificationChannelService;
import com.axd.notificationService.enums.NotificationChannel;
import com.axd.notificationService.enums.NotificationProvider;
import com.axd.notificationService.enums.NotificationRequestStatus;
import com.axd.notificationService.enums.NotificationType;
import com.axd.notificationService.factory.ChannelFactory;
import com.axd.notificationService.model.dto.request.NotificationRequest;
import com.axd.notificationService.model.dto.response.NotificationResponse;
import com.axd.notificationService.model.dto.response.NotificationSendResult;
import com.axd.notificationService.repository.NotificationLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceFinalizationTest {

    @Mock
    private NotificationLogRepository notificationLogRepository;
    @Mock
    private ChannelFactory channelFactory;
    @Mock
    private NotificationRequestStateService notificationRequestStateService;
    @Mock
    private NotificationChannelService channelService;

    @InjectMocks
    private NotificationService notificationService;

    @Test
    void successfulDeliveryRemainsSuccessfulWhenFinalStatePersistenceFails() {
        NotificationRequest request = new NotificationRequest(
                "request-finalization", 42L, NotificationType.DIRECT_CONTENT, NotificationChannel.SMS,
                Map.of("receiverPhoneNumber", "+15555550100", "message", "Hello"));
        NotificationSendResult sendResult = new NotificationSendResult()
                .setProvider(NotificationProvider.TWILIO_SMS)
                .setStatus(NotificationRequestStatus.SUCCESS);
        when(channelFactory.getChannel(NotificationChannel.SMS)).thenReturn(channelService);
        when(channelService.send(eq(request), anyString())).thenReturn(sendResult);
        doThrow(new IllegalStateException("Database unavailable"))
                .when(notificationRequestStateService).complete(anyString(), eq(sendResult));

        NotificationResponse response = notificationService.enqueueNotification(request);

        assertEquals(NotificationRequestStatus.SUCCESS.name(), response.getStatus());
        verify(channelService).send(eq(request), anyString());
        verify(notificationRequestStateService).complete(anyString(), eq(sendResult));
    }
}
