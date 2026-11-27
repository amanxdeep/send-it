package com.axd.notificationService.model.dto.request;

import com.axd.notificationService.enums.NotificationChannel;
import com.axd.notificationService.enums.NotificationType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotificationRequestValidationTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @Test
    void rejectsInvalidCommonFields() {
        NotificationRequest missingFields = new NotificationRequest(
                " ", null, null, null, null);
        assertInvalidField(missingFields, "requestId");
        assertInvalidField(missingFields, "userId");
        assertInvalidField(missingFields, "type");
        assertInvalidField(missingFields, "channel");
        assertInvalidField(missingFields, "data");

        assertInvalidField(request("x".repeat(256), 1L, NotificationChannel.SMS,
                Map.of("receiverPhoneNumber", "+15555550100", "message", "Hi")), "requestId");
        assertInvalidField(request("negative-user", 0L, NotificationChannel.SMS,
                Map.of("receiverPhoneNumber", "+15555550100", "message", "Hi")), "userId");
    }

    @Test
    void rejectsInvalidSmsAndWhatsAppFields() {
        NotificationRequest invalidSms = request("sms-invalid", 1L, NotificationChannel.SMS,
                Map.of("receiverPhoneNumber", "555-0100", "message", " "));
        assertInvalidField(invalidSms, "data.receiverPhoneNumber");
        assertInvalidField(invalidSms, "data.message");

        assertInvalidField(request("sms-too-long", 1L, NotificationChannel.SMS,
                Map.of("receiverPhoneNumber", "+15555550100", "message", "x".repeat(1601))),
                "data.message");
        assertInvalidField(request("whatsapp-invalid", 1L, NotificationChannel.WHATSAPP,
                Map.of("receiverPhoneNumber", "not-e164", "message", "Hello")),
                "data.receiverPhoneNumber");
    }

    @Test
    void rejectsInvalidEmailFields() {
        NotificationRequest invalidEmail = request("email-invalid", 1L, NotificationChannel.EMAIL,
                Map.of("email", "not-an-email", "subject", " ", "body", " "));
        assertInvalidField(invalidEmail, "data.email");
        assertInvalidField(invalidEmail, "data.subject");
        assertInvalidField(invalidEmail, "data.body");

        assertInvalidField(request("email-long-subject", 1L, NotificationChannel.EMAIL,
                Map.of("email", "user@example.com", "subject", "x".repeat(256), "body", "Body")),
                "data.subject");
        assertInvalidField(request("email-long-body", 1L, NotificationChannel.EMAIL,
                Map.of("email", "user@example.com", "subject", "Subject", "body", "x".repeat(100_001))),
                "data.body");
    }

    @Test
    void acceptsValidRequestForEachChannel() {
        assertValid(request("valid-sms", 1L, NotificationChannel.SMS,
                Map.of("receiverPhoneNumber", "+15555550100", "message", "Hello")));
        assertValid(request("valid-whatsapp", 1L, NotificationChannel.WHATSAPP,
                Map.of("receiverPhoneNumber", "+15555550101", "message", "Hello")));
        assertValid(request("valid-email", 1L, NotificationChannel.EMAIL,
                Map.of("email", "user@example.com", "subject", "Hello", "body", "Message")));
    }

    private void assertInvalidField(NotificationRequest request, String field) {
        Set<String> paths = validator.validate(request).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(java.util.stream.Collectors.toSet());
        assertTrue(paths.contains(field), "Expected validation error for " + field + " but got " + paths);
    }

    private void assertValid(NotificationRequest request) {
        Set<ConstraintViolation<NotificationRequest>> violations = validator.validate(request);
        assertTrue(violations.isEmpty(), "Unexpected validation errors: " + violations);
    }

    private NotificationRequest request(String requestId, Long userId, NotificationChannel channel,
                                        Map<String, Object> data) {
        return new NotificationRequest(requestId, userId, NotificationType.DIRECT_CONTENT, channel, data);
    }
}
