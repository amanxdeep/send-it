package com.axd.notificationService.service;

import com.axd.notificationService.exceptions.ResourceNotFoundException;
import com.axd.notificationService.factory.ChannelFactory;
import com.axd.notificationService.model.dto.response.NotificationStatus;
import com.axd.notificationService.model.entity.NotificationLog;
import com.axd.notificationService.repository.NotificationLogRepository;
import com.axd.notificationService.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceStatusTest {

    @Mock
    private NotificationLogRepository notificationLogRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ChannelFactory channelFactory;

    @Mock
    private NotificationLogService notificationLogService;

    @InjectMocks
    private NotificationService notificationService;

    @Test
    void getNotificationStatusLooksUpByNotificationUuid() {
        String notificationId = "550e8400-e29b-41d4-a716-446655440000";
        NotificationLog notificationLog = new NotificationLog();
        notificationLog.setNotificationId(notificationId);
        notificationLog.setState("SUCCESS");
        when(notificationLogRepository.findByNotificationId(notificationId))
                .thenReturn(Optional.of(notificationLog));

        NotificationStatus result = notificationService.getNotificationStatus(notificationId);

        assertEquals("SUCCESS", result.getStatus());
        verify(notificationLogRepository).findByNotificationId(notificationId);
    }

    @Test
    void getNotificationStatusThrowsNotFoundForUnknownUuid() {
        String notificationId = "550e8400-e29b-41d4-a716-446655440000";
        when(notificationLogRepository.findByNotificationId(notificationId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> notificationService.getNotificationStatus(notificationId));

        assertEquals(404, exception.getStatusCode());
        assertEquals("Notification with notificationId " + notificationId + " does not exist",
                exception.getMessage());
    }
}
