package com.axd.notificationService.model.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.LocalDateTime;

@Entity
@Table(indexes = @Index(name = "idx_notification_attempt_notification_id", columnList = "notification_id"))
@Data
public class NotificationAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String notificationId;
    private String provider;
    private String result;
    private String providerNotificationId;
    private String errorMessage;
    private LocalDateTime createdAt;

    @PrePersist
    protected void markCreated() {
        createdAt = LocalDateTime.now();
    }
}
