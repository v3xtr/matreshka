package com.matreshka.notification_service.delivery.http;

import com.matreshka.notification_service.application.port.INotificationService;
import com.matreshka.notification_service.delivery.http.dto.NotificationRequestDTO;
import com.matreshka.notification_service.delivery.http.dto.NotificationResponseDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class NotificationControllerTest {

    @Mock
    private INotificationService notificationService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new NotificationController(notificationService))
                .setControllerAdvice(new NotificationControllerAdvice())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    void getReturnsNotificationsOfAuthenticatedUser() throws Exception {
        authenticate("u1");
        UUID id = UUID.randomUUID();
        when(notificationService.getNotifications("u1")).thenReturn(List.of(new NotificationResponseDTO(id, "hi", "u2", "2026-01-01T00:00")));

        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id.toString()))
                .andExpect(jsonPath("$[0].message").value("hi"));
    }

    @Test
    void postSavesTokenForAuthenticatedUser() throws Exception {
        authenticate("u1");

        mockMvc.perform(post("/api/notifications").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"tok\"}"))
                .andExpect(status().isNoContent());

        verify(notificationService).saveToken("u1", new NotificationRequestDTO("tok"));
    }

    @Test
    void postWithoutPrincipalIsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/notifications").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"tok\"}"))
                .andExpect(status().isUnauthorized());

        verify(notificationService, never()).saveToken(anyString(), any());
    }

    @Test
    void postWithBlankTokenIsRejected() throws Exception {
        authenticate("u1");

        mockMvc.perform(post("/api/notifications").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Некорректный запрос"));

        verify(notificationService, never()).saveToken(anyString(), any());
    }

    @Test
    void postWithMalformedJsonIsBadRequest() throws Exception {
        authenticate("u1");

        mockMvc.perform(post("/api/notifications").contentType(MediaType.APPLICATION_JSON).content("{\"token\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Некорректный запрос"));

        verify(notificationService, never()).saveToken(anyString(), any());
    }

    @Test
    void runtimeFailureHidesTraceContextFromClient() throws Exception {
        authenticate("u1");
        MDC.put("traceId", "trace-1");
        MDC.put("spanId", "span-1");
        when(notificationService.getNotifications("u1")).thenThrow(new IllegalStateException("db down"));

        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Внутренняя ошибка сервера"))
                .andExpect(jsonPath("$.traceId").doesNotExist())
                .andExpect(jsonPath("$.spanId").doesNotExist())
                .andExpect(header().doesNotExist("traceparent"))
                .andExpect(header().doesNotExist("X-Trace-Id"));
    }

    private static void authenticate(String userId) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(userId, null, List.of()));
    }
}
