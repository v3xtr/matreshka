package com.matreshka.authservice.delivery.http;

import com.matreshka.authservice.delivery.http.dto.ErrorResponse;
import com.matreshka.authservice.internal.exceptions.BadRequestException;
import com.matreshka.authservice.internal.exceptions.ConflictException;
import com.matreshka.authservice.internal.exceptions.ExternalServiceException;
import com.matreshka.authservice.internal.exceptions.InvalidCredentialsException;
import com.matreshka.authservice.internal.exceptions.TooManyRequestsException;
import com.matreshka.authservice.internal.exceptions.UnauthorizedException;
import com.matreshka.authservice.internal.exceptions.UserNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.stream.Collectors;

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

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ErrorResponse> handleInvalidCredentialsException(InvalidCredentialsException e) {
        log.warn("Login rejected: invalid credentials");

        return error(HttpStatus.UNAUTHORIZED, e.getMessage(), "INVALID_CREDENTIALS");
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

        return error(HttpStatus.BAD_GATEWAY, "Ошибка внешнего сервиса", "EXTERNAL_SERVICE_UNAVAILABLE");
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ErrorResponse> handleRuntimeException(RuntimeException e) {
        log.error("Unhandled runtime exception: ", e);

        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Внутренняя ошибка сервера", "INTERNAL_SERVER_ERROR");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgumentException(IllegalArgumentException e) {
        log.error("Illegal argument exception: {}", e.getMessage());

        return error(HttpStatus.BAD_REQUEST, "Некорректный запрос", "ILLEGAL_ARGUMENT");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleMethodArgumentNotValidException(MethodArgumentNotValidException e) {
        log.warn("Validation failed: {}", e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getField)
                .collect(Collectors.joining(", ")));

        String message = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .distinct()
                .collect(Collectors.joining("; "));

        return error(HttpStatus.BAD_REQUEST, message.isBlank() ? "Некорректный запрос" : message, "BAD_REQUEST");
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, ServletRequestBindingException.class})
    public ResponseEntity<ErrorResponse> handleMalformedRequest(Exception e) {
        log.warn("Malformed request: {}", e.getClass().getSimpleName());

        return error(HttpStatus.BAD_REQUEST, "Некорректный запрос", "BAD_REQUEST");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        log.warn("Method not supported: {}", e.getMessage());

        return error(HttpStatus.METHOD_NOT_ALLOWED, "Метод не поддерживается", "METHOD_NOT_ALLOWED");
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException e) {
        log.warn("Media type not supported: {}", e.getMessage());

        return error(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Неподдерживаемый формат данных", "UNSUPPORTED_MEDIA_TYPE");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoResourceFound(NoResourceFoundException e) {
        log.warn("Resource not found: {}", e.getMessage());

        return error(HttpStatus.NOT_FOUND, "Не найдено", "NOT_FOUND");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleException(Exception e) {
        log.error("Unhandled exception: ", e);

        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Внутренняя ошибка сервера", "INTERNAL_SERVER_ERROR");
    }

    private static ResponseEntity<ErrorResponse> error(HttpStatus httpStatus, String message, String status) {
        return ResponseEntity.status(httpStatus).body(new ErrorResponse(message, status));
    }
}
