package com.axd.notificationService.exceptions;

public class ResourceNotFoundException extends RuntimeException implements AbstractException {

    private final int statusCode;

    public ResourceNotFoundException(String message) {
        super(message);
        this.statusCode = 404;
    }

    public ResourceNotFoundException(String message, int statusCode) {
        super(message);
        this.statusCode = statusCode;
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
