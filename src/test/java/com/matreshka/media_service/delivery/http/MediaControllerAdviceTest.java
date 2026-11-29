package com.matreshka.media_service.delivery.http;

import com.matreshka.media_service.internal.infrastructure.exception.UnAuthorizedException;
import org.apache.coyote.BadRequestException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class MediaControllerAdviceTest {

    private final MediaControllerAdvice advice = new MediaControllerAdvice();

    @BeforeEach
    void setUp() {
        MDC.put("traceId", "trace-1");
        MDC.put("spanId", "span-1");
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void internalErrorHidesDetailsAndTrace() {
        ResponseEntity<String> response = advice.handleInternalServerError(new IllegalStateException("secret detail"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isEqualTo("Внутренняя ошибка сервера");
        assertThat(response.getHeaders().isEmpty()).isTrue();
    }

    @Test
    void badRequestExposesOnlyMessage() {
        ResponseEntity<String> response = advice.handleBadRequestException(new BadRequestException("bad"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isEqualTo("bad");
        assertThat(response.getHeaders().isEmpty()).isTrue();
    }

    @Test
    void unauthorizedExposesOnlyMessage() {
        ResponseEntity<String> response = advice.handleUnAuthorizedException(new UnAuthorizedException("nope"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody()).isEqualTo("Требуется авторизация");
        assertThat(response.getHeaders().isEmpty()).isTrue();
    }
}
