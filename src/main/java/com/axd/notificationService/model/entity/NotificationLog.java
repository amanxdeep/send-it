package com.axd.notificationService.model.entity;

import jakarta.persistence.*;
import lombok.Data;

@Entity
@Table(
        uniqueConstraints = @UniqueConstraint(
                name = "uk_notification_log_request_id",
                columnNames = "request_id"
        ),
        indexes = @Index(name = "idx_notification_log_user_id", columnList = "user_id")
)
@Data
public class NotificationLog extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String requestId;

    private String notificationId;
    private Long userId;
    private String eventId;
    private String type;
    private String channel;
    private String provider;
    private String providerNotificationId;
    private String state;
    @Column(length = 2000)
    private String errorMessage;

}