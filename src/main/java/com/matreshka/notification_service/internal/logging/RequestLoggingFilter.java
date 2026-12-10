package com.matreshka.notification_service.internal.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.slf4j.MDC;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * Logs one line per HTTP request (method, path, status, duration) and puts the caller's user id
 * into the MDC, so every log line written while handling the request shows who made it.
 * Together with the trace id from the log pattern this shows each hop of a request between services.
 *
 * <p>It is added to the security chain after authentication and before authorization,
 * so 401 and 403 answers are logged as well. Query strings are not logged: they can carry personal data.
 */
@Slf4j
public class RequestLoggingFilter extends OncePerRequestFilter {

    public static final String USER_ID_MDC_KEY = "userId";

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return request.getRequestURI().startsWith("/actuator");
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        long startNanos = System.nanoTime();
        String userId = currentUserId();
        if (userId != null) {
            MDC.put(USER_ID_MDC_KEY, userId);
        }

        try {
            filterChain.doFilter(request, response);
            logCompleted(request, response.getStatus(), elapsedMillis(startNanos));
        } catch (IOException | ServletException | RuntimeException e) {
            log.error("HTTP {} {} failed durationMs={}", request.getMethod(), request.getRequestURI(),
                    elapsedMillis(startNanos), e);
            throw e;
        } finally {
            MDC.remove(USER_ID_MDC_KEY);
        }
    }

    private static void logCompleted(HttpServletRequest request, int status, long durationMillis) {
        String format = "HTTP {} {} status={} durationMs={}";
        if (status >= 500) {
            log.error(format, request.getMethod(), request.getRequestURI(), status, durationMillis);
        } else if (status >= 400) {
            log.warn(format, request.getMethod(), request.getRequestURI(), status, durationMillis);
        } else {
            log.info(format, request.getMethod(), request.getRequestURI(), status, durationMillis);
        }
    }

    private static String currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }
        return authentication.getName();
    }

    private static long elapsedMillis(long startNanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
    }
}
