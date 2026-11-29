package com.matreshka.profile_service.delivery.http;

import com.matreshka.profile_service.delivery.http.dto.ErrorResponse;
import com.matreshka.profile_service.internal.infrastructure.exceptions.ForbiddenException;
import jakarta.persistence.EntityNotFoundException;
import org.apache.coyote.BadRequestException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;

import java.lang.reflect.RecordComponent;

import static org.assertj.core.api.Assertions.assertThat;

class ProfileControllerAdviceTest {

    private final ProfileControllerAdvice advice = new ProfileControllerAdvice();

    @BeforeEach
    void putTraceContextThatMustNotLeak() {
        MDC.put("traceId", "trace-1");
        MDC.put("spanId", "span-1");
    }

    @AfterEach
    void clearTraceContext() {
        MDC.clear();
    }

    @Test
    void forbidden() {
        assertError(advice.handleForbiddenException(new ForbiddenException("no")), HttpStatus.FORBIDDEN, "no");
    }

    @Test
    void badRequest() {
        assertError(advice.handleBadRequestException(new BadRequestException("bad")), HttpStatus.BAD_REQUEST, "bad");
    }

    @Test
    void notFound() {
        assertError(advice.handleNotFoundException(new EntityNotFoundException("missing")), HttpStatus.NOT_FOUND, "missing");
    }

    @Test
    void accessDenied() {
        assertError(advice.handleAccessDeniedException(new AccessDeniedException("denied")), HttpStatus.FORBIDDEN, "denied");
    }

    @Test
    void runtime() {
        assertError(advice.handleRuntimeException(new IllegalStateException("boom")), HttpStatus.INTERNAL_SERVER_ERROR, "boom");
    }

    @Test
    void errorBodyCarriesOnlyMessage() {
        assertThat(ErrorResponse.class.getRecordComponents())
                .extracting(RecordComponent::getName)
                .containsExactly("message");
    }

    private static void assertError(ResponseEntity<ErrorResponse> response, HttpStatus status, String message) {
        assertThat(response.getStatusCode()).isEqualTo(status);
        assertThat(response.getBody()).isEqualTo(new ErrorResponse(message));
    }
}
