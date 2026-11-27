package com.axd.notificationService.exceptions.handler;

import com.axd.notificationService.exceptions.ResourceNotFoundException;
import com.axd.notificationService.exceptions.NotificationDeliveryException;
import com.axd.notificationService.exceptions.NotificationInProgressException;
import com.axd.notificationService.exceptions.ValidationException;
import com.axd.notificationService.model.dto.response.GenericError;
import com.axd.notificationService.model.dto.response.GenericResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.MethodArgumentNotValidException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionsHandler {

    /**
     * Handles ValidationException - Custom validation errors
     */
    @ExceptionHandler(ValidationException.class)
    public ResponseEntity<GenericResponse<Object>> handleValidationException(ValidationException ex) {
        log.warn("Validation exception: {}", ex.getMessage());
        
        HttpStatus status = HttpStatus.valueOf(ex.getStatusCode());
        
        return buildErrorResponse(status, ex.getMessage());
    }

    /**
     * Handles ResourceNotFoundException - Resource not found errors
     */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<GenericResponse<Object>> handleResourceNotFoundException(ResourceNotFoundException ex) {
        log.warn("Resource not found: {}", ex.getMessage());
        
        HttpStatus status = HttpStatus.valueOf(ex.getStatusCode());
        
        return buildErrorResponse(status, ex.getMessage());
    }

    @ExceptionHandler(NotificationInProgressException.class)
    public ResponseEntity<GenericResponse<Object>> handleNotificationInProgressException(
            NotificationInProgressException ex) {
        GenericError error = new GenericError();
        error.setCode(HttpStatus.CONFLICT.value());
        error.setMessage(ex.getMessage());
        error.setNotificationId(ex.getNotificationId());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(GenericResponse.buildFailure(error));
    }

    @ExceptionHandler(NotificationDeliveryException.class)
    public ResponseEntity<GenericResponse<Object>> handleNotificationDeliveryException(
            NotificationDeliveryException ex) {
        GenericError error = new GenericError();
        error.setCode(HttpStatus.BAD_GATEWAY.value());
        error.setMessage(ex.getMessage());
        error.setNotificationId(ex.getNotificationId());
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(GenericResponse.buildFailure(error));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<GenericResponse<Object>> handleMethodArgumentNotValidException(
            MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getDefaultMessage())
                .findFirst()
                .orElse("Request validation failed");
        return buildErrorResponse(HttpStatus.BAD_REQUEST, message);
    }

    /**
     * Catch-all handler for any unhandled exceptions.
     * Logs the full stack trace for debugging and returns a generic error response.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<GenericResponse<Object>> handleUnhandledException(Exception ex) {
        log.error("Unhandled exception occurred: ", ex);
        return buildErrorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred. Please try again later.");
    }

    /**
     * Builds a consistent error response with GenericResponse structure
     */
    private ResponseEntity<GenericResponse<Object>> buildErrorResponse(HttpStatus status, String message) {
        GenericError error = new GenericError();
        error.setCode(status.value());
        error.setMessage(message);
        
        return ResponseEntity
                .status(status)
                .body(GenericResponse.buildFailure(error));
    }
}
