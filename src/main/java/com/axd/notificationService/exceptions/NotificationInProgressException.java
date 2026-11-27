package com.axd.notificationService.exceptions;

public class NotificationInProgressException extends RuntimeException {

    private final String notificationId;

    public NotificationInProgressException(String notificationId) {
        super("Notification request is already in progress");
        this.notificationId = notificationId;
    }

    public String getNotificationId() {
        return notificationId;
    }
}
