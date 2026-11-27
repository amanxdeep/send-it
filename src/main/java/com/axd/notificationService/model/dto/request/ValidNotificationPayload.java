package com.axd.notificationService.model.dto.request;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = NotificationPayloadValidator.class)
public @interface ValidNotificationPayload {
    String message() default "Invalid notification payload";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
