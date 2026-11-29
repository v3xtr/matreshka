package com.matreshka.media_service.internal.filter;

import com.matreshka.media_service.internal.infrastructure.security.port.IJwtProvider;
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
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthFilterTest {

    @Mock
    private IJwtProvider jwtProvider;

    @InjectMocks
    private AuthFilter authFilter;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void validCookieAuthenticatesUser() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/media/photos");
        request.setCookies(new Cookie("other", "x"), new Cookie("access_token", "tok"));
        when(jwtProvider.isValidToken("tok")).thenReturn(true);
        when(jwtProvider.extractUserId("tok")).thenReturn("u1");
        MockFilterChain chain = new MockFilterChain();

        authFilter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal()).isEqualTo("u1");
        assertThat(chain.getRequest()).isSameAs(request);
    }

    @Test
    void invalidTokenLeavesRequestUnauthenticated() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/media/photos");
        request.setCookies(new Cookie("access_token", "bad"));
        when(jwtProvider.isValidToken("bad")).thenReturn(false);
        MockFilterChain chain = new MockFilterChain();

        authFilter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isSameAs(request);
        verify(jwtProvider, never()).extractUserId(any());
    }

    @Test
    void missingCookiesPassThrough() throws Exception {
        MockFilterChain chain = new MockFilterChain();

        authFilter.doFilter(new MockHttpServletRequest("GET", "/api/media/photos"), new MockHttpServletResponse(), chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
        verifyNoInteractions(jwtProvider);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness"})
    void actuatorHealthSkipsTokenCheck(String path) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setCookies(new Cookie("access_token", "tok"));
        MockFilterChain chain = new MockFilterChain();

        authFilter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isSameAs(request);
        verifyNoInteractions(jwtProvider);
    }
}
