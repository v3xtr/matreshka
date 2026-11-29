package com.matreshka.chat_service.delivery.http;

import com.matreshka.chat_service.delivery.http.dto.ErrorResponse;
import com.matreshka.chat_service.internal.exceptions.ConflictException;
import com.matreshka.chat_service.internal.exceptions.ForbiddenException;
import com.matreshka.chat_service.internal.exceptions.NotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class ChatControllerAdviceTest {

    private final ChatControllerAdvice advice = new ChatControllerAdvice();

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
    void errorBodiesNeverExposeTraceContext() {
        Stream.of(
                advice.handleException(new IllegalStateException("x")),
                advice.handleConflictException(new ConflictException("x")),
                advice.handleForbiddenException(new ForbiddenException("x")),
                advice.handleNotFoundException(new NotFoundException("x"))
        ).forEach(response -> {
            assertThat(response.getBody().toString()).doesNotContain("trace-1", "span-1");
            assertThat(response.getHeaders().headerNames()).noneMatch(name -> name.toLowerCase().contains("trace"));
        });
        assertThat(Arrays.stream(ErrorResponse.class.getRecordComponents()).map(RecordComponent::getName)).containsExactly("message");
    }

    @Test
    void unexpectedExceptionHidesDetails() {
        ResponseEntity<ErrorResponse> response = advice.handleException(new IllegalStateException("secret"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isEqualTo(new ErrorResponse("Внутренняя ошибка сервера"));
    }

    @Test
    void frameworkExceptionKeepsStatusWithGenericMessage() {
        ResponseEntity<ErrorResponse> response = advice.handleException(new HttpRequestMethodNotSupportedException("DELETE"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
        assertThat(response.getBody()).isEqualTo(new ErrorResponse("Метод не поддерживается"));
    }

    @Test
    void conflictExceptionMapsTo409() {
        ResponseEntity<ErrorResponse> response = advice.handleConflictException(new ConflictException("conflict"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isEqualTo(new ErrorResponse("conflict"));
    }

    @Test
    void forbiddenExceptionMapsTo403() {
        ResponseEntity<ErrorResponse> response = advice.handleForbiddenException(new ForbiddenException("forbidden"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).isEqualTo(new ErrorResponse("forbidden"));
    }

    @Test
    void notFoundExceptionMapsTo404() {
        ResponseEntity<ErrorResponse> response = advice.handleNotFoundException(new NotFoundException("missing"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isEqualTo(new ErrorResponse("missing"));
    }
}
