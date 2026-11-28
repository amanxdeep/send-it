package com.axd.notificationService.security;

import com.axd.notificationService.model.dto.response.NotificationStatus;
import com.axd.notificationService.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiKeySecurityIntegrationTest {

    private static final String API_KEY = "test-api-key-for-integration-tests-only";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NotificationService notificationService;

    @Test
    void notificationEndpointRejectsMissingAndInvalidApiKeys() throws Exception {
        mockMvc.perform(get("/notifications/status/notification-id"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value(401));

        mockMvc.perform(get("/notifications/status/notification-id")
                        .header(ApiKeyAuthenticationFilter.API_KEY_HEADER, "incorrect"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.message").value("A valid X-API-Key header is required"));
    }

    @Test
    void validApiKeyAllowsNotificationEndpoint() throws Exception {
        when(notificationService.getNotificationStatus("notification-id"))
                .thenReturn(new NotificationStatus("SUCCESS"));

        mockMvc.perform(get("/notifications/status/notification-id")
                        .header(ApiKeyAuthenticationFilter.API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUCCESS"));

        verify(notificationService).getNotificationStatus("notification-id");
    }

    @Test
    void actuatorAndSwaggerEndpointsRequireApiKey() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/actuator/health")
                        .header(ApiKeyAuthenticationFilter.API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs")
                        .header(ApiKeyAuthenticationFilter.API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk());
    }

    @Test
    void corsAllowsOnlyConfiguredOriginAndApiKeyHeader() throws Exception {
        mockMvc.perform(options("/notifications/status/notification-id")
                        .header("Origin", "https://client.example.test")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "X-API-Key"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://client.example.test"))
                .andExpect(header().string("Access-Control-Allow-Headers", "X-API-Key"));

        mockMvc.perform(options("/notifications/status/notification-id")
                        .header("Origin", "https://unlisted.example.test")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void sendEndpointIsNotReachedWithoutApiKey() throws Exception {
        mockMvc.perform(post("/notifications/send")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"requestId":"security-check","userId":42,"type":"DIRECT_CONTENT",
                                 "channel":"SMS","data":{"receiverPhoneNumber":"+15555550100","message":"Hello"}}
                                """))
                .andExpect(status().isUnauthorized());
    }
}
