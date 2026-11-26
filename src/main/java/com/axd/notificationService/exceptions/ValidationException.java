package com.axd.notificationService.exceptions;

public class ValidationException extends RuntimeException implements AbstractException {

    private final int statusCode;

    public ValidationException(String message, int statusCode) {
        super(message);
        this.statusCode = statusCode;
    }

    public ValidationException(String message) {
        super(message);
        this.statusCode = 400;
    }

    @Override
    public int getStatusCode() {
        return statusCode;
    }

    @Override
    public String getErrorMessage() {
        return getMessage();
    }
}
