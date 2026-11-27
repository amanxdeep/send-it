package com.axd.notificationService.controller;

import com.axd.notificationService.exceptions.ResourceNotFoundException;
import com.axd.notificationService.exceptions.NotificationDeliveryException;
import com.axd.notificationService.exceptions.NotificationInProgressException;
import com.axd.notificationService.exceptions.ValidationException;
import com.axd.notificationService.exceptions.handler.GlobalExceptionsHandler;
import com.axd.notificationService.model.dto.response.NotificationStatus;
import com.axd.notificationService.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.xpath;

@ExtendWith(MockitoExtension.class)
class NotificationControllerStatusTest {

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private NotificationController notificationController;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = standaloneSetup(notificationController)
                .setControllerAdvice(new GlobalExceptionsHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void getStatusUsesNotificationUuidAndReturnsStatus() throws Exception {
        String notificationId = "550e8400-e29b-41d4-a716-446655440000";
        when(notificationService.getNotificationStatus(notificationId))
                .thenReturn(new NotificationStatus("SUCCESS"));

        mockMvc.perform(get("/notifications/status/{notificationId}", notificationId))
                .andExpect(status().isOk())
                .andExpect(xpath("/GenericResponse/data/status").string("SUCCESS"));

        verify(notificationService).getNotificationStatus(notificationId);
    }

    @Test
    void getStatusReturns404WhenNotificationDoesNotExist() throws Exception {
        String notificationId = "550e8400-e29b-41d4-a716-446655440000";
        when(notificationService.getNotificationStatus(notificationId))
                .thenThrow(new ResourceNotFoundException("Notification not found"));

        mockMvc.perform(get("/notifications/status/{notificationId}", notificationId))
                .andExpect(status().isNotFound())
                .andExpect(xpath("/GenericResponse/error/code").string("404"))
                .andExpect(xpath("/GenericResponse/error/message").string("Notification not found"));
    }

    @Test
    void validationExceptionUsesBadRequestByDefault() throws Exception {
        when(notificationService.getNotificationStatus("invalid"))
                .thenThrow(new ValidationException("Invalid notification ID"));

        mockMvc.perform(get("/notifications/status/invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(xpath("/GenericResponse/error/code").string("400"))
                .andExpect(xpath("/GenericResponse/error/message").string("Invalid notification ID"));
    }

    @Test
    void duplicateInProgressReturnsConflictAndNotificationId() throws Exception {
        when(notificationService.enqueueNotification(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new NotificationInProgressException("notification-123"));

        mockMvc.perform(post("/notifications/send")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"requestId":"request-123","userId":42,"type":"DIRECT_CONTENT",
                                 "channel":"SMS","data":{"receiverPhoneNumber":"+15555550100","message":"Hello"}}
                                """))
                .andExpect(status().isConflict())
                .andExpect(xpath("/GenericResponse/error/code").string("409"))
                .andExpect(xpath("/GenericResponse/error/notificationId").string("notification-123"));
    }

    @Test
    void deliveryFailureReturnsBadGatewayAndNotificationId() throws Exception {
        when(notificationService.enqueueNotification(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new NotificationDeliveryException("notification-456"));

        mockMvc.perform(post("/notifications/send")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"requestId":"request-456","userId":42,"type":"DIRECT_CONTENT",
                                 "channel":"SMS","data":{"receiverPhoneNumber":"+15555550100","message":"Hello"}}
                                """))
                .andExpect(status().isBadGateway())
                .andExpect(xpath("/GenericResponse/error/code").string("502"))
                .andExpect(xpath("/GenericResponse/error/notificationId").string("notification-456"));
    }

    @Test
    void invalidSendPayloadReturnsBadRequestInGenericResponseShape() throws Exception {
        mockMvc.perform(post("/notifications/send")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"requestId":"request-789","userId":42,"type":"DIRECT_CONTENT",
                                 "channel":"SMS","data":{"receiverPhoneNumber":"invalid","message":"Hello"}}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(xpath("/GenericResponse/error/code").string("400"))
                .andExpect(xpath("/GenericResponse/error/message").string("data.receiverPhoneNumber must be a valid E.164 phone number"));
    }
}
