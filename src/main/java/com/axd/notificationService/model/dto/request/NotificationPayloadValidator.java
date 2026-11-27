package com.axd.notificationService.model.dto.request;

import com.axd.notificationService.constants.AppConstants;
import com.axd.notificationService.enums.NotificationChannel;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Map;
import java.util.regex.Pattern;

public class NotificationPayloadValidator implements ConstraintValidator<ValidNotificationPayload, NotificationRequest> {

    private static final Pattern E164_PATTERN = Pattern.compile("^\\+[1-9][0-9]{1,14}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?"
                    + "(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+$");
    private static final int MESSAGE_MAX_LENGTH = 1600;
    private static final int EMAIL_SUBJECT_MAX_LENGTH = 255;
    private static final int EMAIL_BODY_MAX_LENGTH = 100_000;

    @Override
    public boolean isValid(NotificationRequest request, ConstraintValidatorContext context) {
        if (request == null || request.getChannel() == null || request.getData() == null) {
            return true;
        }

        Map<String, Object> data = request.getData();
        return switch (request.getChannel()) {
            case SMS, WHATSAPP -> validPhoneAndMessage(data, context);
            case EMAIL -> validEmailFields(data, context);
        };
    }

    private boolean validPhoneAndMessage(Map<String, Object> data, ConstraintValidatorContext context) {
        boolean valid = true;
        Object phone = data.get(AppConstants.RECEIVER_PHONE_NUMBER);
        if (!(phone instanceof String phoneNumber) || !E164_PATTERN.matcher(phoneNumber).matches()) {
            addViolation(context, AppConstants.RECEIVER_PHONE_NUMBER, "must be a valid E.164 phone number");
            valid = false;
        }

        Object message = data.get(AppConstants.MESSAGE);
        if (!(message instanceof String text) || text.isBlank() || text.length() > MESSAGE_MAX_LENGTH) {
            addViolation(context, AppConstants.MESSAGE,
                    "must be non-blank and at most " + MESSAGE_MAX_LENGTH + " characters");
            valid = false;
        }
        return valid;
    }

    private boolean validEmailFields(Map<String, Object> data, ConstraintValidatorContext context) {
        boolean valid = true;
        Object email = data.get(AppConstants.EMAIL);
        if (!(email instanceof String address) || !EMAIL_PATTERN.matcher(address).matches()) {
            addViolation(context, AppConstants.EMAIL, "must be a valid email address");
            valid = false;
        }

        Object subject = data.get(AppConstants.SUBJECT);
        if (!(subject instanceof String text) || text.isBlank() || text.length() > EMAIL_SUBJECT_MAX_LENGTH) {
            addViolation(context, AppConstants.SUBJECT,
                    "must be non-blank and at most " + EMAIL_SUBJECT_MAX_LENGTH + " characters");
            valid = false;
        }

        Object body = data.get(AppConstants.BODY);
        if (!(body instanceof String text) || text.isBlank() || text.length() > EMAIL_BODY_MAX_LENGTH) {
            addViolation(context, AppConstants.BODY,
                    "must be non-blank and at most " + EMAIL_BODY_MAX_LENGTH + " characters");
            valid = false;
        }
        return valid;
    }

    private void addViolation(ConstraintValidatorContext context, String field, String message) {
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate("data." + field + " " + message)
                .addPropertyNode("data")
                .addPropertyNode(field)
                .addConstraintViolation();
    }
}
