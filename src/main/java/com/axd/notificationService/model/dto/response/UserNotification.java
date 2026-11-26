package com.axd.notificationService.model.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class UserNotification {
    private Long userId;
    private List<UserNotificationItem> notifications;
}
