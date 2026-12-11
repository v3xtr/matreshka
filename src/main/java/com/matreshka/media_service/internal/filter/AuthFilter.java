package com.matreshka.media_service.internal.filter;

import com.matreshka.media_service.internal.infrastructure.security.port.IJwtProvider;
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
import java.util.Set;

@RequiredArgsConstructor
@Component
@Slf4j
public class AuthFilter extends OncePerRequestFilter {

    private static final Set<String> ACTUATOR_PATHS = Set.of(
            "/actuator/health",
            "/actuator/health/liveness",
            "/actuator/health/readiness",
            "/actuator/prometheus",
            "/actuator/metrics"
    );

    private final IJwtProvider jwtProvider;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {

        String path = request.getRequestURI();

        if (ACTUATOR_PATHS.contains(path)) {

            log.debug("[AuthFilter] Skipping auth for actuator path: {}", path);
            filterChain.doFilter(request, response);
            return;
        }

        log.debug("[AuthFilter] Incoming {} {}", request.getMethod(), path);

        String token = null;
        Cookie[] cookies = request.getCookies();

        if (cookies != null) {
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

            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                    userId,
                    null,
                    Collections.emptyList()
            );

            SecurityContextHolder.getContext().setAuthentication(auth);
            filterChain.doFilter(request, response);
        } else {
            if (token != null) {
                log.warn("[AuthFilter] Rejected invalid access token for {}", path);
            }
            filterChain.doFilter(request, response);
        }
    }
}