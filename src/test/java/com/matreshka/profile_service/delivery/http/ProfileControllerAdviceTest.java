package com.matreshka.profile_service.delivery.http;

import com.matreshka.profile_service.delivery.http.dto.ErrorResponse;
import com.matreshka.profile_service.internal.infrastructure.exceptions.ConflictException;
import com.matreshka.profile_service.internal.infrastructure.exceptions.ForbiddenException;
import com.matreshka.profile_service.internal.infrastructure.exceptions.NotFoundException;
import jakarta.persistence.EntityNotFoundException;
import com.matreshka.profile_service.internal.infrastructure.exceptions.BadRequestException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;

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
        assertError(advice.handleBadRequestException(new BadRequestException("Некорректный тип профиля")), HttpStatus.BAD_REQUEST, "Некорректный тип профиля");
    }

    @Test
    void notFound() {
        assertError(advice.handleNotFoundException(new NotFoundException("missing")), HttpStatus.NOT_FOUND, "missing");
    }

    @Test
    void entityNotFoundHidesDetails() {
        assertError(advice.handleEntityNotFoundException(new EntityNotFoundException("Unable to find User with id 1")), HttpStatus.NOT_FOUND, "Не найдено");
    }

    @Test
    void conflict() {
        assertError(advice.handleConflictException(new ConflictException("dup")), HttpStatus.CONFLICT, "dup");
    }

    @Test
    void accessDenied() {
        assertError(advice.handleAccessDeniedException(new AccessDeniedException("Access Denied")), HttpStatus.FORBIDDEN, "Доступ запрещён");
    }

    @Test
    void runtime() {
        assertError(advice.handleException(new IllegalStateException("boom")), HttpStatus.INTERNAL_SERVER_ERROR, "Внутренняя ошибка сервера");
    }

    @Test
    void frameworkExceptionKeepsStatusWithGenericMessage() {
        assertError(advice.handleException(new HttpRequestMethodNotSupportedException("DELETE")), HttpStatus.METHOD_NOT_ALLOWED, "Метод не поддерживается");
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
