package com.matreshka.feed_service.internal.middlewares;

import com.matreshka.feed_service.internal.infrastructure.security.port.IJwtProvider;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthFilterTest {

    @Mock IJwtProvider jwtProvider;
    @InjectMocks AuthFilter authFilter;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private MockFilterChain run(MockHttpServletRequest request) throws Exception {
        MockFilterChain chain = new MockFilterChain();
        authFilter.doFilter(request, new MockHttpServletResponse(), chain);
        return chain;
    }

    @Test
    void authenticatesUserFromValidAccessTokenCookie() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/feed/video/favorites");
        request.setCookies(new Cookie("access_token", "jwt"));
        when(jwtProvider.isValidToken("jwt")).thenReturn(true);
        when(jwtProvider.extractUserId("jwt")).thenReturn("user-1");

        MockFilterChain chain = run(request);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal()).isEqualTo("user-1");
    }

    @Test
    void leavesRequestAnonymousForInvalidToken() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/feed/video/favorites");
        request.setCookies(new Cookie("access_token", "bad"));
        when(jwtProvider.isValidToken("bad")).thenReturn(false);

        MockFilterChain chain = run(request);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void skipsTokenCheckForSwaggerPaths() throws Exception {
        MockFilterChain chain = run(new MockHttpServletRequest("GET", "/swagger-ui/index.html"));

        assertThat(chain.getRequest()).isNotNull();
        verifyNoInteractions(jwtProvider);
    }
}
