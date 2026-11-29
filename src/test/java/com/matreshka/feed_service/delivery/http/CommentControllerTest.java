package com.matreshka.feed_service.delivery.http;

import com.matreshka.feed_service.application.port.ICommentsService;
import com.matreshka.feed_service.delivery.http.dto.CommentRequestDTO;
import com.matreshka.feed_service.internal.configs.SecurityConfig;
import com.matreshka.feed_service.internal.infrastructure.security.port.IJwtProvider;
import com.matreshka.feed_service.internal.middlewares.AuthFilter;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CommentController.class)
@Import({SecurityConfig.class, AuthFilter.class, FeedAdvice.class})
class CommentControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean ICommentsService commentsService;
    @MockitoBean IJwtProvider jwtProvider;

    private final UUID videoId = UUID.randomUUID();
    private final Cookie auth = new Cookie("access_token", "jwt");

    @BeforeEach
    void setUp() {
        when(jwtProvider.isValidToken("jwt")).thenReturn(true);
        when(jwtProvider.extractUserId("jwt")).thenReturn("user-1");
    }

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    private String body() {
        return "{\"videoId\":\"" + videoId + "\",\"text\":\"hi\"}";
    }

    @Test
    void addCommentUsesAuthenticatedUser() throws Exception {
        mockMvc.perform(post("/api/feed/comments").cookie(auth)
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isOk());

        verify(commentsService).addComment(new CommentRequestDTO(videoId, "hi", null), "user-1");
    }

    @Test
    void addCommentRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/feed/comments")
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(commentsService);
    }

    @Test
    void serviceFailureMapsToInternalServerErrorWithoutTraceData() throws Exception {
        MDC.put("traceId", "trace-1");
        MDC.put("spanId", "span-1");
        doThrow(new IllegalStateException("db down")).when(commentsService).addComment(any(), eq("user-1"));

        mockMvc.perform(post("/api/feed/comments").cookie(auth)
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("db down"))))
                .andExpect(content().string(not(containsString("trace-1"))))
                .andExpect(content().string(not(containsString("span-1"))))
                .andExpect(header().doesNotExist("traceparent"))
                .andExpect(header().doesNotExist("b3"));
    }
}
