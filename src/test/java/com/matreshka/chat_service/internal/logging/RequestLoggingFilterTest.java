package com.matreshka.chat_service.internal.logging;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.IOException;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(OutputCaptureExtension.class)
class RequestLoggingFilterTest {

    private final RequestLoggingFilter filter = new RequestLoggingFilter();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void logsRequestAndExposesUserIdOnlyWhileHandlingIt(CapturedOutput output) throws ServletException, IOException {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated("u1", null, Collections.emptyList()));
        AtomicReference<String> userIdInChain = new AtomicReference<>();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(new MockHttpServletRequest("GET", "/api/chat/user-rooms"), response, (req, res) -> {
            userIdInChain.set(MDC.get(RequestLoggingFilter.USER_ID_MDC_KEY));
            ((MockHttpServletResponse) res).setStatus(403);
        });

        assertThat(userIdInChain).hasValue("u1");
        assertThat(MDC.get(RequestLoggingFilter.USER_ID_MDC_KEY)).isNull();
        assertThat(output).contains("WARN").contains("HTTP GET /api/chat/user-rooms status=403 durationMs=");
    }

    @Test
    void logsFailuresWithStackTraceAndRethrows(CapturedOutput output) {
        assertThatThrownBy(() -> filter.doFilter(new MockHttpServletRequest("POST", "/api/chat/get-or-create-room"),
                new MockHttpServletResponse(), (req, res) -> {
                    throw new IllegalStateException("boom");
                })).isInstanceOf(IllegalStateException.class);

        assertThat(output).contains("HTTP POST /api/chat/get-or-create-room failed").contains("IllegalStateException: boom");
    }

    @Test
    void skipsActuatorProbes(CapturedOutput output) throws ServletException, IOException {
        filter.doFilter(new MockHttpServletRequest("GET", "/actuator/health"), new MockHttpServletResponse(), (req, res) -> { });

        assertThat(output).doesNotContain("HTTP GET /actuator/health");
    }
}
