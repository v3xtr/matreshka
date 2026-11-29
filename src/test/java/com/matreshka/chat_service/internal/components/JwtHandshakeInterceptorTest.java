package com.matreshka.chat_service.internal.components;

import com.matreshka.chat_service.internal.infrastructure.security.port.IJwtProvider;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtHandshakeInterceptorTest {

    @Mock
    private IJwtProvider jwtProvider;
    
    @InjectMocks
    private JwtHandshakeInterceptor interceptor;

    private Map<String, Object> handshake(Cookie... cookies) {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest();
        if (cookies.length > 0) {
            servletRequest.setCookies(cookies);
        }
        Map<String, Object> attributes = new HashMap<>();
        boolean proceed = interceptor.beforeHandshake(new ServletServerHttpRequest(servletRequest),
                new ServletServerHttpResponse(new MockHttpServletResponse()), null, attributes);
        assertThat(proceed).isTrue();
        return attributes;
    }

    @Test
    void validTokenStoresUserIdInSessionAttributes() {
        when(jwtProvider.isValidToken("t")).thenReturn(true);
        when(jwtProvider.extractUserId("t")).thenReturn("u1");

        assertThat(handshake(new Cookie("access_token", "t"))).containsEntry("id", "u1");
    }

    @Test
    void invalidTokenDoesNotStoreUserId() {
        when(jwtProvider.isValidToken("t")).thenReturn(false);

        assertThat(handshake(new Cookie("access_token", "t"))).doesNotContainKey("id");
    }

    @Test
    void missingCookieDoesNotStoreUserId() {
        assertThat(handshake()).isEmpty();
    }
}
