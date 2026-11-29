package com.matreshka.chat_service.internal.middleware;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.matreshka.chat_service.internal.infrastructure.security.port.IJwtProvider;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthFilterTest {

    @Mock
    private IJwtProvider jwtProvider;
    @InjectMocks
    private AuthFilter authFilter;

    private final Logger logger = (Logger) LoggerFactory.getLogger(AuthFilter.class);
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();

    @BeforeEach
    void setUp() {
        logger.setLevel(Level.DEBUG);
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(logs);
        logger.setLevel(null);
        SecurityContextHolder.clearContext();
    }

    private static MockHttpServletRequest request(String uri, Cookie... cookies) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        if (cookies.length > 0) {
            request.setCookies(cookies);
        }
        return request;
    }

    @Test
    void validAccessTokenAuthenticatesUser() throws Exception {
        when(jwtProvider.isValidToken("t")).thenReturn(true);
        when(jwtProvider.extractUserId("t")).thenReturn("u1");
        MockFilterChain chain = new MockFilterChain();

        authFilter.doFilter(request("/api/chat/user-rooms", new Cookie("other", "x"), new Cookie("access_token", "t")), new MockHttpServletResponse(), chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal()).isEqualTo("u1");
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void invalidTokenLeavesRequestAnonymous() throws Exception {
        when(jwtProvider.isValidToken("t")).thenReturn(false);
        MockFilterChain chain = new MockFilterChain();

        authFilter.doFilter(request("/api/chat/user-rooms", new Cookie("access_token", "t")), new MockHttpServletResponse(), chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void logsNeverContainCookieValuesOrTokens() throws Exception {
        when(jwtProvider.isValidToken("secret-token")).thenReturn(false);

        authFilter.doFilter(request("/api/chat/user-rooms", new Cookie("session", "secret-cookie"), new Cookie("access_token", "secret-token")),
                new MockHttpServletResponse(), new MockFilterChain());

        assertThat(logs.list).extracting(ILoggingEvent::getFormattedMessage)
                .noneMatch(message -> message.contains("secret-token") || message.contains("secret-cookie"));
        assertThat(logs.list).filteredOn(event -> event.getLevel() == Level.DEBUG)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(message -> message.contains("access_token"));
        assertThat(logs.list).filteredOn(event -> event.getLevel() == Level.WARN).hasSize(1);
        assertThat(logs.list).filteredOn(event -> event.getLevel() == Level.INFO).isEmpty();
    }

    @Test
    void missingCookiesLeavesRequestAnonymous() throws Exception {
        MockFilterChain chain = new MockFilterChain();

        authFilter.doFilter(request("/api/chat/user-rooms"), new MockHttpServletResponse(), chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
        verifyNoInteractions(jwtProvider);
    }

    @Test
    void websocketPathSkipsAuthentication() throws Exception {
        MockFilterChain chain = new MockFilterChain();

        authFilter.doFilter(request("/chat-websocket/info", new Cookie("access_token", "t")), new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isNotNull();
        verifyNoInteractions(jwtProvider);
    }
}
