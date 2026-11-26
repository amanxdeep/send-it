package com.axd.notificationService.model.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class NotificationResponse {

    private String id;      // Generated notification UUID
    private String status;  // SUCCESS, FAILURE, PENDING
}
