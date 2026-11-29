package com.matreshka.notification_service.delivery.http;

import com.matreshka.notification_service.delivery.http.dto.ErrorResponseDTO;
import org.junit.jupiter.api.AfterEach;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationControllerAdviceTest {

    private final NotificationControllerAdvice advice = new NotificationControllerAdvice();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void returnsGenericMessageWithoutTraceContext() {
        MDC.put("traceId", "trace-1");
        MDC.put("spanId", "span-1");

        ResponseEntity<ErrorResponseDTO> response = advice.handleException(new RuntimeException("boom"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isEqualTo(new ErrorResponseDTO("Внутренняя ошибка сервера"));
        assertThat(response.getHeaders().headerNames()).doesNotContain("traceparent", "X-Trace-Id", "b3");
    }

    @Test
    void validationFailuresReturnGenericBadRequest() {
        List<Exception> failures = List.of(
                new ConstraintViolationException("token: must not be blank", Set.of()),
                new MissingServletRequestParameterException("page", "int"),
                new MethodArgumentTypeMismatchException("abc", Integer.class, "page", null, new NumberFormatException("abc"))
        );

        for (Exception failure : failures) {
            ResponseEntity<ErrorResponseDTO> response = advice.handleBadRequest(failure);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody()).isEqualTo(new ErrorResponseDTO("Некорректный запрос"));
        }
    }
}
