package com.axd.notificationService.model.dto.request;

import com.axd.notificationService.enums.NotificationType;
import com.axd.notificationService.enums.NotificationChannel;
import lombok.AllArgsConstructor;
import lombok.Data;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.Map;

@Data
@AllArgsConstructor
@ValidNotificationPayload
public class NotificationRequest {
    @NotBlank(message = "requestId must not be blank")
    @Size(max = 255, message = "requestId must be at most 255 characters")
    private String requestId;           // Idempotency key
    // Idempotency key is a unique identifier for a notification request to ensure that the notification is not sent multiple times
    @NotNull(message = "userId is required")
    @Positive(message = "userId must be positive")
    private Long userId;                // Target user: The user ID to receive the notification
    @NotNull(message = "type is required")
    private NotificationType type;      // TEMPLATE_BASED or DIRECT_CONTENT: The type of notification to send
    @NotNull(message = "channel is required")
    private NotificationChannel channel; // EMAIL, SMS, WHATSAPP
    @NotNull(message = "data is required")
    private Map<String, Object> data;   // Dynamic content/template data: The data to be used in the notification template



}
