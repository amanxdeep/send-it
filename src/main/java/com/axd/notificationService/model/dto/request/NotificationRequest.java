package com.axd.notificationService.model.dto.request;

import com.axd.notificationService.enums.NotificationType;
import com.axd.notificationService.enums.NotificationChannel;
import lombok.AllArgsConstructor;
import lombok.Data;
import java.util.Map;

@Data
@AllArgsConstructor
public class NotificationRequest {
    private String requestId;           // Idempotency key
    // Idempotency key is a unique identifier for a notification request to ensure that the notification is not sent multiple times
    private Long userId;                // Target user: The user ID to receive the notification
    private NotificationType type;      // TEMPLATE_BASED or DIRECT_CONTENT: The type of notification to send
    private NotificationChannel channel; // EMAIL, SMS, WHATSAPP
    private Map<String, Object> data;   // Dynamic content/template data: The data to be used in the notification template



}
