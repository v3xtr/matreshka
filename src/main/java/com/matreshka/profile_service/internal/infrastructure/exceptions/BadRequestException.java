package com.matreshka.profile_service.internal.infrastructure.exceptions;

/** The request is well-formed but its content is invalid; the message is shown to the user. */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
        super(message);
    }
}
