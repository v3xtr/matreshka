package com.matreshka.media_service.delivery.http;

import com.matreshka.media_service.internal.infrastructure.exception.ForbiddenException;
import org.apache.coyote.BadRequestException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.model.S3Exception;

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
    void forbiddenReturnsPredefinedMessage() {
        ResponseEntity<String> response = advice.handleForbidden(new ForbiddenException("details"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).isEqualTo("Доступ запрещён");
    }

    @Test
    void s3ClientErrorsBecomeBadRequest() {
        S3Exception noSuchUpload = (S3Exception) S3Exception.builder().statusCode(404).message("NoSuchUpload").build();

        ResponseEntity<String> response = advice.handleS3(noSuchUpload);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isEqualTo("Некорректный запрос");
    }

    @Test
    void s3ServerErrorsBecomeBadGatewayWithoutDetails() {
        S3Exception serverError = (S3Exception) S3Exception.builder().statusCode(500).message("internal s3 detail").build();

        assertThat(advice.handleS3(serverError).getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(advice.handleS3(serverError).getBody()).isEqualTo("Ошибка внешнего сервиса");
        assertThat(advice.handleSdk(SdkClientException.create("connection refused")).getBody()).isEqualTo("Ошибка внешнего сервиса");
    }
}
