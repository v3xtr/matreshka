package com.matreshla.vk_oauth.delivery.http;

import com.matreshla.vk_oauth.application.port.IOAuthService;
import com.matreshla.vk_oauth.delivery.http.dto.CombinedUserResponseDTO;
import com.matreshla.vk_oauth.delivery.http.dto.UserResponseDTO;
import com.matreshla.vk_oauth.internal.configs.SecurityConfig;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OAuthController.class)
@Import(SecurityConfig.class)
class OAuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private IOAuthService oAuthService;

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void returnsAuthorizeUrlWithNoStore() throws Exception {
        when(oAuthService.formUrl()).thenReturn(new IOAuthService.AuthorizationUrl("https://id.vk.ru/authorize?x=1", "state-1"));

        mockMvc.perform(get("/api/oauth/vk-url"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.url").value("https://id.vk.ru/authorize?x=1"))
                .andExpect(cookie().value("vk_oauth_state", "state-1"))
                .andExpect(cookie().httpOnly("vk_oauth_state", true))
                .andExpect(cookie().secure("vk_oauth_state", true))
                .andExpect(cookie().path("vk_oauth_state", "/api/oauth"))
                .andExpect(cookie().attribute("vk_oauth_state", "SameSite", "Lax"));
    }

    @Test
    void authenticateReturnsUserAndSetsSecureHttpOnlyCookies() throws Exception {
        UserResponseDTO user = new UserResponseDTO("1", "Ivan", "+7", "i@p.ru");
        when(oAuthService.authanticate("code", "device", "state"))
                .thenReturn(new CombinedUserResponseDTO(user, "access", "refresh"));

        mockMvc.perform(get("/api/oauth/vk-authenticate")
                        .param("code", "code")
                        .param("device_id", "device")
                        .param("state", "state")
                        .cookie(new Cookie("vk_oauth_state", "state")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("1"))
                .andExpect(jsonPath("$.name").value("Ivan"))
                .andExpect(cookie().value("access_token", "access"))
                .andExpect(cookie().httpOnly("access_token", true))
                .andExpect(cookie().secure("access_token", true))
                .andExpect(cookie().maxAge("access_token", 15 * 60))
                .andExpect(cookie().value("refresh_token", "refresh"))
                .andExpect(cookie().httpOnly("refresh_token", true))
                .andExpect(cookie().maxAge("refresh_token", 7 * 24 * 60 * 60))
                .andExpect(cookie().attribute("access_token", "SameSite", "Lax"))
                .andExpect(cookie().maxAge("vk_oauth_state", 0));
    }

    @Test
    void missingDeviceIdIsBadRequest() throws Exception {
        mockMvc.perform(get("/api/oauth/vk-authenticate").param("code", "code").param("state", "state"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Некорректный запрос"));
    }

    @Test
    void failuresAreMappedToInternalErrorWithoutLeakingTraceContext() throws Exception {
        when(oAuthService.authanticate("code", "device", "state")).thenThrow(new RuntimeException("boom"));
        MDC.put("traceId", "trace-1");
        MDC.put("spanId", "span-1");

        mockMvc.perform(get("/api/oauth/vk-authenticate")
                        .param("code", "code")
                        .param("device_id", "device")
                        .param("state", "state")
                        .cookie(new Cookie("vk_oauth_state", "state")))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string("Внутренняя ошибка сервера"))
                .andExpect(content().string(not(containsString("trace-1"))))
                .andExpect(content().string(not(containsString("span-1"))))
                .andExpect(header().doesNotExist("traceparent"))
                .andExpect(header().doesNotExist("X-Trace-Id"))
                .andExpect(header().doesNotExist("X-B3-TraceId"));
    }

    @Test
    void callbackWithoutStateCookieIsRejected() throws Exception {
        mockMvc.perform(get("/api/oauth/vk-authenticate")
                        .param("code", "code")
                        .param("device_id", "device")
                        .param("state", "state"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().string("Требуется авторизация"))
                .andExpect(cookie().doesNotExist("access_token"));

        verifyNoInteractions(oAuthService);
    }

    @Test
    void callbackWithForeignStateIsRejected() throws Exception {
        mockMvc.perform(get("/api/oauth/vk-authenticate")
                        .param("code", "attacker-code")
                        .param("device_id", "device")
                        .param("state", "attacker-state")
                        .cookie(new Cookie("vk_oauth_state", "victim-state")))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(oAuthService);
    }
}
