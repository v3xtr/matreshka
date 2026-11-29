package com.matreshka.profile_service.delivery.http;

import com.matreshka.profile_service.application.port.IProfileService;
import com.matreshka.profile_service.application.port.IReviewService;
import com.matreshka.profile_service.delivery.broker.BrokerProducer;
import com.matreshka.profile_service.delivery.broker.dto.UserUpdatedEvent;
import com.matreshka.profile_service.delivery.http.dto.EmployeeRequestDTO;
import com.matreshka.profile_service.delivery.http.dto.ReviewRequestDTO;
import com.matreshka.profile_service.delivery.http.dto.UserResponseDTO;
import com.matreshka.profile_service.delivery.http.dto.UserUpdateRequestDTO;
import com.matreshka.profile_service.internal.configs.SecurityConfig;
import com.matreshka.profile_service.internal.infrastructure.exceptions.ForbiddenException;
import com.matreshka.profile_service.internal.infrastructure.exceptions.NotFoundException;
import com.matreshka.profile_service.internal.infrastructure.persistence.ROLE;
import com.matreshka.profile_service.internal.infrastructure.security.port.IJwtProvider;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(OutputCaptureExtension.class)
@WebMvcTest(controllers = {ProfileController.class, ReviewController.class}, properties = {
        "spring.application.name=profile-service",
        "logging.pattern.correlation=[${spring.application.name:},%X{traceId:-},%X{spanId:-}] "
})
@Import(SecurityConfig.class)
class ProfileControllerTest {

    private static final Cookie TOKEN = new Cookie("access_token", "t");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AccessDeniedHandler accessDeniedHandler;

    @MockitoBean
    private IProfileService profileService;
    @MockitoBean
    private IReviewService reviewService;
    @MockitoBean
    private BrokerProducer brokerProducer;
    @MockitoBean
    private IJwtProvider jwtProvider;

    @BeforeEach
    void setUp() {
        when(jwtProvider.isValidToken("t")).thenReturn(true);
        when(jwtProvider.extractUserId("t")).thenReturn("u1");
    }

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void getProfileReturnsProfileForAnonymousCaller() throws Exception {
        when(profileService.getProfile("u2", "anonymousUser")).thenReturn(profile("u2", false));

        mockMvc.perform(get("/api/profile/u2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("u2"))
                .andExpect(jsonPath("$.city").value("Moscow"))
                .andExpect(jsonPath("$.editable").value(false));

        verify(profileService, times(1)).getProfile("u2", "anonymousUser");
    }

    @Test
    void getProfilePassesAuthenticatedUser() throws Exception {
        when(profileService.getProfile("u1", "u1")).thenReturn(profile("u1", true));

        mockMvc.perform(get("/api/profile/u1").cookie(TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.editable").value(true));
    }

    @Test
    void getProfileNotFoundHidesTraceContextFromClientButLogsIt(CapturedOutput output) throws Exception {
        MDC.put("traceId", "trace-1");
        MDC.put("spanId", "span-1");
        when(profileService.getProfile("missing", "anonymousUser")).thenThrow(new NotFoundException("Пользователь не найден"));

        mockMvc.perform(get("/api/profile/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Пользователь не найден"))
                .andExpect(jsonPath("$.traceId").doesNotExist())
                .andExpect(jsonPath("$.spanId").doesNotExist())
                .andExpect(header().doesNotExist("X-Trace-Id"))
                .andExpect(header().doesNotExist("traceparent"))
                .andExpect(header().doesNotExist("b3"));

        assertThat(output).contains("[profile-service,trace-1,span-1]").contains("Not found exception: Пользователь не найден");
    }

    @Test
    void updateProfilePublishesUpdatedUser() throws Exception {
        UserUpdatedEvent event = new UserUpdatedEvent("u1", "a.png", "Ivan", "5.0");
        when(profileService.updateProfile(eq("u1"), any(UserUpdateRequestDTO.class))).thenReturn(event);

        mockMvc.perform(put("/api/profile/update").cookie(TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ivan\",\"city\":\"Moscow\"}"))
                .andExpect(status().isNoContent());

        verify(profileService).updateProfile(eq("u1"), argThat(dto ->
                "Ivan".equals(dto.name().get()) && "Moscow".equals(dto.city().get()) && dto.address() == null));
        verify(brokerProducer).publishUpdatedUser(event);
    }

    @Test
    void updateEmployeeForbiddenReturns403() throws Exception {
        doThrow(new ForbiddenException("Доступ запрещён")).when(profileService).updateEmployee(eq("u1"), any());

        mockMvc.perform(put("/api/profile/update-employee").cookie(TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"7\",\"name\":\"Petr\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Доступ запрещён"));
    }

    @Test
    void addEmployeeDelegatesForAuthenticatedUser() throws Exception {
        mockMvc.perform(post("/api/profile/add-employee").cookie(TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Petr\",\"role\":\"COMPANY\",\"position\":\"lead\"}"))
                .andExpect(status().isNoContent());

        verify(profileService).addEmployee("u1", new EmployeeRequestDTO("Petr", ROLE.COMPANY, "lead"));
    }

    @Test
    void createReviewReturnsCreated() throws Exception {
        mockMvc.perform(post("/api/profile/reviews").cookie(TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetUserId\":\"u2\",\"authorId\":\"u1\",\"ratingValue\":4,\"comment\":\"ok\"}"))
                .andExpect(status().isCreated());

        verify(reviewService).createReview(new ReviewRequestDTO("u2", "u1", 4, "ok"));
    }

    @Test
    void createReviewIgnoresBodyAuthorId() throws Exception {
        mockMvc.perform(post("/api/profile/reviews").cookie(TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetUserId\":\"u2\",\"authorId\":\"spoofed\",\"ratingValue\":1,\"comment\":\"bad\"}"))
                .andExpect(status().isCreated());

        verify(reviewService).createReview(new ReviewRequestDTO("u2", "u1", 1, "bad"));
    }

    @Test
    void replyToOwnReviewUsesPrincipal() throws Exception {
        UUID reviewId = UUID.randomUUID();

        mockMvc.perform(patch("/api/profile/reviews/{id}/reply", reviewId).cookie(TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"replyText\":\"thanks\"}"))
                .andExpect(status().isOk());

        verify(reviewService).replyToReview(reviewId, "u1", "thanks");
    }

    @Test
    void updateProfileDistinguishesExplicitNullFromAbsentField() throws Exception {
        when(profileService.updateProfile(eq("u1"), any(UserUpdateRequestDTO.class)))
                .thenReturn(new UserUpdatedEvent("u1", null, "Ivan", "5.0"));

        mockMvc.perform(put("/api/profile/update").cookie(TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"city\":null,\"avatarUrl\":null}"))
                .andExpect(status().isNoContent());

        verify(profileService).updateProfile(eq("u1"), argThat(dto ->
                dto.city() != null && dto.city().get() == null
                        && dto.avatarUrl() != null && dto.avatarUrl().get() == null
                        && dto.name() == null && dto.address() == null));
    }

    @Test
    void malformedJsonReturns400ErrorBody() throws Exception {
        mockMvc.perform(put("/api/profile/update").cookie(TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Некорректный формат запроса"));
        mockMvc.perform(put("/api/profile/update-employee").cookie(TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"7\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Некорректный формат запроса"));

        verifyNoInteractions(profileService, brokerProducer);
    }

    @Test
    void updateProfileRejectsClearingName() throws Exception {
        mockMvc.perform(put("/api/profile/update").cookie(TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Имя не может быть пустым"));

        verifyNoInteractions(profileService, brokerProducer);
    }

    @Test
    void updateProfileRejectsClearingType() throws Exception {
        mockMvc.perform(put("/api/profile/update").cookie(TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Тип профиля не может быть пустым"));

        verifyNoInteractions(profileService, brokerProducer);
    }

    @Test
    void updateEmployeeDistinguishesExplicitNullFromAbsentField() throws Exception {
        mockMvc.perform(put("/api/profile/update-employee").cookie(TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"7\",\"role\":\"COMPANY\",\"position\":null}"))
                .andExpect(status().isNoContent());

        verify(profileService).updateEmployee(eq("u1"), argThat(dto ->
                "7".equals(dto.id())
                        && dto.name() == null
                        && dto.role().get() == ROLE.COMPANY
                        && dto.position() != null && dto.position().get() == null));
    }

    @Test
    void updateEmployeeRejectsClearingRequiredFields() throws Exception {
        mockMvc.perform(put("/api/profile/update-employee").cookie(TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"7\",\"name\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Имя сотрудника не может быть пустым"));
        mockMvc.perform(put("/api/profile/update-employee").cookie(TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"7\",\"role\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Роль сотрудника не может быть пустой"));
        mockMvc.perform(put("/api/profile/update-employee").cookie(TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Petr\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(profileService);
    }

    @Test
    void replyToForeignReviewReturns403() throws Exception {
        UUID reviewId = UUID.randomUUID();
        doThrow(new ForbiddenException("Вы не можете отвечать на чужие отзывы"))
                .when(reviewService).replyToReview(reviewId, "u1", "thanks");

        mockMvc.perform(patch("/api/profile/reviews/{id}/reply", reviewId).cookie(TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"replyText\":\"thanks\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Вы не можете отвечать на чужие отзывы"));
    }

    @Test
    void anonymousWritesAreRejected() throws Exception {
        mockMvc.perform(put("/api/profile/update").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"x\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.message").value("Требуется авторизация"));
        mockMvc.perform(post("/api/profile/add-employee").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"x\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.message").value("Требуется авторизация"));
        mockMvc.perform(put("/api/profile/update-employee").contentType(MediaType.APPLICATION_JSON).content("{\"id\":\"1\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.message").value("Требуется авторизация"));
        mockMvc.perform(post("/api/profile/reviews").contentType(MediaType.APPLICATION_JSON).content("{\"targetUserId\":\"u2\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.message").value("Требуется авторизация"));
        mockMvc.perform(patch("/api/profile/reviews/{id}/reply", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"replyText\":\"x\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.message").value("Требуется авторизация"));

        verifyNoInteractions(profileService, reviewService, brokerProducer);
    }

    @Test
    void invalidTokenWriteIsRejected() throws Exception {
        when(jwtProvider.isValidToken("bad")).thenReturn(false);

        mockMvc.perform(put("/api/profile/update").cookie(new Cookie("access_token", "bad"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"x\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.message").value("Требуется авторизация"));

        verifyNoInteractions(profileService);
    }

    @Test
    void accessDeniedHandlerWritesRussianJson() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        accessDeniedHandler.handle(new MockHttpServletRequest(), response, new AccessDeniedException("Access Denied"));

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentType()).isEqualTo("application/json;charset=UTF-8");
        assertThat(response.getContentAsString()).isEqualTo("{\"message\":\"Доступ запрещён\"}");
    }

    private static UserResponseDTO profile(String id, boolean editable) {
        return new UserResponseDTO(id, "i@x.ru", "Ivan", null, null, null, "Moscow",
                List.of(), List.of(), ROLE.PRIVATE_PERSON, editable, 5, null);
    }
}
