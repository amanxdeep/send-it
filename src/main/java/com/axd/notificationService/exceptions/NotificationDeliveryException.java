package com.axd.notificationService.exceptions;

public class NotificationDeliveryException extends RuntimeException {

    private final String notificationId;

    public NotificationDeliveryException(String notificationId) {
        super("Notification could not be delivered");
        this.notificationId = notificationId;
    }

    public String getNotificationId() {
        return notificationId;
    }
}
