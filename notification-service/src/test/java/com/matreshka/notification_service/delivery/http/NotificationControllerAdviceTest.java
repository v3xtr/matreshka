package com.matreshka.notification_service.delivery.http;

import com.matreshka.notification_service.delivery.http.dto.ErrorResponseDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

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
        assertThat(response.getBody()).isEqualTo(new ErrorResponseDTO("Внутряняя Ошибка Сервера"));
        assertThat(response.getHeaders().headerNames()).doesNotContain("traceparent", "X-Trace-Id", "b3");
    }
}
