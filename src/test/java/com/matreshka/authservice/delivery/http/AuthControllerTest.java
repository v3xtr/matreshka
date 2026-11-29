package com.matreshka.authservice.delivery.http;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.matreshka.authservice.application.model.AuthenticationResult;
import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.application.port.AuthUseCase;
import com.matreshka.authservice.application.port.NotificationUseCase;
import com.matreshka.authservice.application.port.VerificationUseCase;
import com.matreshka.authservice.delivery.http.dto.LoginUserRequest;
import com.matreshka.authservice.delivery.http.dto.LoginUserResponse;
import com.matreshka.authservice.delivery.http.dto.RegisterUserRequest;
import com.matreshka.authservice.delivery.http.dto.RegisterUserResponse;
import com.matreshka.authservice.internal.exceptions.BadRequestException;
import com.matreshka.authservice.internal.exceptions.ConflictException;
import com.matreshka.authservice.internal.exceptions.ExternalServiceException;
import com.matreshka.authservice.internal.exceptions.TooManyRequestsException;
import com.matreshka.authservice.internal.exceptions.UnauthorizedException;
import com.matreshka.authservice.internal.exceptions.UserNotFoundException;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    private static final String REGISTER_BODY = """
            {"email":"user@mail.ru","phone":"+79991234567","name":"Ivan","password":"password1"}
            """;

    @Mock
    private AuthUseCase authService;

    @Mock
    private NotificationUseCase notificationService;

    @Mock
    private VerificationUseCase verificationService;

    @InjectMocks
    private AuthController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new AuthControllerAdvice()).build();
        MDC.put("traceId", "trace-1");
        MDC.put("spanId", "span-1");
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void registerReturnsCreatedUserAndSetsSecureCookies() throws Exception {
        when(authService.register(any(RegisterUserRequest.class))).thenReturn(new AuthenticationResult<>(
                new RegisterUserResponse("100", "Ivan", "+79991234567", "user@mail.ru"), "access", "refresh"));

        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(REGISTER_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("100"))
                .andExpect(cookie().value("access_token", "access"))
                .andExpect(cookie().httpOnly("access_token", true))
                .andExpect(cookie().secure("access_token", true))
                .andExpect(cookie().value("refresh_token", "refresh"))
                .andExpect(cookie().maxAge("refresh_token", 7 * 24 * 60 * 60));
    }

    @Test
    void invalidRegisterRequestIsRejectedBeforeService() throws Exception {
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bad\",\"phone\":\"1\",\"name\":\"\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @Test
    void checkCodeDelegatesToVerification() throws Exception {
        when(verificationService.verifyCode("user@mail.ru", "123456", VerificationType.EMAIL)).thenReturn(true);

        mockMvc.perform(post("/api/auth/check-code").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"to\":\"user@mail.ru\",\"code\":\"123456\",\"type\":\"email\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(true));
    }

    @Test
    void phoneLoginIsAccepted() throws Exception {
        when(authService.login(new LoginUserRequest("+79991234567", "password1"))).thenReturn(new AuthenticationResult<>(
                new LoginUserResponse("100", "Ivan", "+79991234567", "user@mail.ru"), "access", "refresh"));

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"+79991234567\",\"password\":\"password1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("100"))
                .andExpect(cookie().value("access_token", "access"));
    }

    @Test
    void emailLoginIsAccepted() throws Exception {
        when(authService.login(new LoginUserRequest("user@mail.ru", "password1"))).thenReturn(new AuthenticationResult<>(
                new LoginUserResponse("100", "Ivan", "+79991234567", "user@mail.ru"), "access", "refresh"));

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"user@mail.ru\",\"password\":\"password1\"}"))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"not-an-email", "user@", "@mail.ru", "+7999", "12345", "8 999 123 45 67"})
    void malformedLoginIsRejectedBeforeService(String login) throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"" + login + "\",\"password\":\"password1\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @Test
    void validationErrorsReturnRussianFieldMessages() throws Exception {
        mockMvc.perform(post("/api/auth/sendmail").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.message").value("Email не должен быть пустым"));
    }

    @Test
    void malformedBodyDoesNotLeakParserDetails() throws Exception {
        mockMvc.perform(post("/api/auth/sendmail").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Некорректный запрос"));
    }

    @Test
    void refreshWithoutCookieIsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/auth/refresh")).andExpect(status().isUnauthorized());

        verifyNoInteractions(authService);
    }

    @Test
    void refreshSetsNewAccessCookie() throws Exception {
        when(authService.refreshAccessToken("refresh")).thenReturn("new-access");

        mockMvc.perform(post("/api/auth/refresh").cookie(new Cookie("refresh_token", "refresh")))
                .andExpect(status().isNoContent())
                .andExpect(cookie().value("access_token", "new-access"));
    }

    @Test
    void errorLogCarriesTraceContext() throws Exception {
        Logger logger = (Logger) LoggerFactory.getLogger(AuthControllerAdvice.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        doThrow(new ConflictException("exists")).when(notificationService).sendMail("user@mail.ru");

        try {
            mockMvc.perform(post("/api/auth/sendmail").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"user@mail.ru\"}"))
                    .andExpect(status().isConflict());
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list).singleElement().satisfies(event -> assertThat(event.getMDCPropertyMap())
                .containsEntry("traceId", "trace-1")
                .containsEntry("spanId", "span-1"));
    }

    static Stream<Arguments> errors() {
        return Stream.of(
                Arguments.of(new BadRequestException("wrong"), 400, "BAD_REQUEST", "wrong"),
                Arguments.of(new ConflictException("exists"), 409, "CONFLICT", "exists"),
                Arguments.of(new UserNotFoundException("missing"), 404, "USER_NOT_FOUND", "missing"),
                Arguments.of(new UnauthorizedException("login"), 401, "SESSION_EXPIRED", "login"),
                Arguments.of(new TooManyRequestsException("slow down"), 429, "TOO_MANY_REQUESTS", "slow down"),
                Arguments.of(new ExternalServiceException("smtp"), 502, "EXTERNAL_SERVICE_UNAVAILABLE", "Ошибка внешнего сервиса"),
                Arguments.of(new IllegalArgumentException("bad"), 400, "ILLEGAL_ARGUMENT", "Некорректный запрос"),
                Arguments.of(new IllegalStateException("secret detail"), 500, "INTERNAL_SERVER_ERROR", "Внутренняя ошибка сервера")
        );
    }

    @ParameterizedTest
    @MethodSource("errors")
    void errorsAreMappedWithoutLeakingTraceContext(RuntimeException exception, int httpStatus, String code, String message) throws Exception {
        doThrow(exception).when(notificationService).sendMail("user@mail.ru");

        mockMvc.perform(post("/api/auth/sendmail").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"user@mail.ru\"}"))
                .andExpect(status().is(httpStatus))
                .andExpect(jsonPath("$.status").value(code))
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(jsonPath("$.traceId").doesNotExist())
                .andExpect(jsonPath("$.spanId").doesNotExist())
                .andExpect(header().doesNotExist("X-Trace-Id"))
                .andExpect(header().doesNotExist("traceparent"));
    }
}
