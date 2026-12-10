package com.matreshka.chat_service.delivery.socket;

import com.matreshka.chat_service.delivery.http.dto.ErrorResponse;
import com.matreshka.chat_service.internal.exceptions.ForbiddenException;
import com.matreshka.chat_service.internal.exceptions.NotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ControllerAdvice;

/**
 * Error handling for STOMP message handlers. Errors are sent only to the user whose frame failed,
 * on /user/queue/errors. Expected rejections carry their Russian message; anything else is logged with
 * its stack trace and answered with a generic message.
 */
@Slf4j
@ControllerAdvice(assignableTypes = ChatSocket.class)
public class ChatSocketExceptionHandler {

    private static final String ERRORS_QUEUE = "/queue/errors";

    @MessageExceptionHandler({NotFoundException.class, ForbiddenException.class, AccessDeniedException.class})
    @SendToUser(destinations = ERRORS_QUEUE, broadcast = false)
    public ErrorResponse handleRejected(RuntimeException e) {
        log.warn("STOMP message rejected: {}", e.getMessage());
        return new ErrorResponse(e.getMessage());
    }

    @MessageExceptionHandler
    @SendToUser(destinations = ERRORS_QUEUE, broadcast = false)
    public ErrorResponse handleUnexpected(Exception e) {
        log.error("Unexpected error while handling STOMP message", e);
        return new ErrorResponse("Внутренняя ошибка сервера");
    }
}
