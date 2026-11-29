package com.matreshka.notification_service.internal.middleware;

import com.matreshka.notification_service.internal.infrastructure.security.port.IJwtProvider;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Set;

@RequiredArgsConstructor
@Component
@Slf4j
public class AuthFilter extends OncePerRequestFilter {

    private static final Set<String> UNFILTERED_PATHS = Set.of(
            "/actuator/health",
            "/actuator/prometheus",
            "/actuator/metrics",
            "/favicon.ico"
    );

    private static final List<String> DOCS_PATH_PARTS = List.of("/api-docs", "/swagger-ui", "/webjars");

    private final IJwtProvider jwtProvider;

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        String path = request.getRequestURI();
        return UNFILTERED_PATHS.contains(path) || DOCS_PATH_PARTS.stream().anyMatch(path::contains);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {

        String path = request.getRequestURI();
        log.debug("[AuthFilter] Incoming path: {}", path);

        String token = null;
        Cookie[] cookies = request.getCookies();

        if (cookies != null) {
            log.debug("[AuthFilter] Cookies received: {}", cookies.length);
            for (Cookie c : cookies) {
                log.debug("[AuthFilter] Cookie present: name='{}'", c.getName());
                if ("access_token".equals(c.getName())) {
                    token = c.getValue();
                }
            }
        } else {
            log.debug("[AuthFilter] No cookies at all");
        }

        if (token != null && jwtProvider.isValidToken(token)) {
            String userId = jwtProvider.extractUserId(token);
            log.debug("[AuthFilter] Token valid for user {} at {}", userId, path);

            var auth = new UsernamePasswordAuthenticationToken(
                    userId,
                    null,
                    Collections.emptyList()
            );

            SecurityContextHolder.getContext().setAuthentication(auth);
        } else if (token != null) {
            log.warn("[AuthFilter] Rejected invalid access token for {}", path);
        } else {
            log.debug("[AuthFilter] No access token presented for {}", path);
        }
        filterChain.doFilter(request, response);
    }
}
