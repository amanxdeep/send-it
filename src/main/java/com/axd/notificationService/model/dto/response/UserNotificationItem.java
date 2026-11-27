package com.axd.notificationService.model.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class UserNotificationItem {

    private Long id;
    private String notificationId;
    private String channel;
    private String provider;
    private String state;
    private LocalDateTime createdAt;
}
