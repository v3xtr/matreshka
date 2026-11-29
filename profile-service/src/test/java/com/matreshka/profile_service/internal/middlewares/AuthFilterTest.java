package com.matreshka.profile_service.internal.middlewares;

import com.matreshka.profile_service.internal.infrastructure.security.port.IJwtProvider;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthFilterTest {

    @Mock
    private IJwtProvider jwtProvider;

    @InjectMocks
    private AuthFilter authFilter;

    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final MockFilterChain chain = new MockFilterChain();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/health", "/actuator/prometheus", "/actuator/metrics"})
    void skipsActuatorEndpoints(String path) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setCookies(new Cookie("access_token", "t"));

        authFilter.doFilter(request, response, chain);

        verifyNoInteractions(jwtProvider);
        assertThat(chain.getRequest()).isSameAs(request);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void validTokenAuthenticatesUser() throws Exception {
        when(jwtProvider.isValidToken("t")).thenReturn(true);
        when(jwtProvider.extractUserId("t")).thenReturn("u1");

        authFilter.doFilter(requestWithCookies(new Cookie("other", "x"), new Cookie("access_token", "t")), response, chain);

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth.getPrincipal()).isEqualTo("u1");
        assertThat(auth.isAuthenticated()).isTrue();
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void invalidTokenLeavesRequestAnonymous() throws Exception {
        when(jwtProvider.isValidToken("bad")).thenReturn(false);

        authFilter.doFilter(requestWithCookies(new Cookie("access_token", "bad")), response, chain);

        verify(jwtProvider, never()).extractUserId("bad");
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void missingCookiesLeavesRequestAnonymous() throws Exception {
        authFilter.doFilter(new MockHttpServletRequest("GET", "/api/profile/u1"), response, chain);

        verifyNoInteractions(jwtProvider);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
    }

    private static MockHttpServletRequest requestWithCookies(Cookie... cookies) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/profile/u1");
        request.setCookies(cookies);
        return request;
    }
}
