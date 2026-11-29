package com.matreshka.authservice.delivery.http;

import com.matreshka.authservice.delivery.http.dto.ErrorResponse;
import com.matreshka.authservice.internal.exceptions.BadRequestException;
import com.matreshka.authservice.internal.exceptions.ConflictException;
import com.matreshka.authservice.internal.exceptions.ExternalServiceException;
import com.matreshka.authservice.internal.exceptions.TooManyRequestsException;
import com.matreshka.authservice.internal.exceptions.UnauthorizedException;
import com.matreshka.authservice.internal.exceptions.UserNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Slf4j
@RestControllerAdvice
public class AuthControllerAdvice {

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ErrorResponse> handleBadRequestException(BadRequestException e) {
        log.error("Bad request exception: {}", e.getMessage());

        return error(HttpStatus.BAD_REQUEST, e.getMessage(), "BAD_REQUEST");
    }

    @ExceptionHandler(UserNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleUserNotFoundException(UserNotFoundException e) {
        log.error("User not found exception: {}", e.getMessage());

        return error(HttpStatus.NOT_FOUND, e.getMessage(), "USER_NOT_FOUND");
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ErrorResponse> handleConflictException(ConflictException e) {
        log.error("Conflict exception: {}", e.getMessage());

        return error(HttpStatus.CONFLICT, e.getMessage(), "CONFLICT");
    }

    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ErrorResponse> handleUnauthorizedException(UnauthorizedException e) {
        log.error("Unauthorized exception: {}", e.getMessage());

        return error(HttpStatus.UNAUTHORIZED, e.getMessage(), "SESSION_EXPIRED");
    }

    @ExceptionHandler(TooManyRequestsException.class)
    public ResponseEntity<ErrorResponse> handleTooManyRequestsException(TooManyRequestsException e) {
        log.warn("Too many requests exception: {}", e.getMessage());

        return error(HttpStatus.TOO_MANY_REQUESTS, e.getMessage(), "TOO_MANY_REQUESTS");
    }

    @ExceptionHandler(ExternalServiceException.class)
    public ResponseEntity<ErrorResponse> handleExternalServiceException(ExternalServiceException e) {
        log.error("External service exception: ", e);

        return error(HttpStatus.BAD_GATEWAY, e.getMessage(), "EXTERNAL_SERVICE_UNAVAILABLE");
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ErrorResponse> handleRuntimeException(RuntimeException e) {
        log.error("Unhandled runtime exception: ", e);

        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Внутренняя ошибка сервера", "INTERNAL_SERVER_ERROR");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgumentException(IllegalArgumentException e) {
        log.error("Illegal argument exception: {}", e.getMessage());

        return error(HttpStatus.BAD_REQUEST, e.getMessage(), "ILLEGAL_ARGUMENT");
    }

    private static ResponseEntity<ErrorResponse> error(HttpStatus httpStatus, String message, String status) {
        return ResponseEntity.status(httpStatus).body(new ErrorResponse(message, status));
    }
}
