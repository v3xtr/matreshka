package com.matreshka.feed_service.delivery.http;

import com.matreshka.feed_service.application.port.ILikeService;
import com.matreshka.feed_service.delivery.http.dto.LikeRequestDTO;
import com.matreshka.feed_service.internal.NotFoundException;
import com.matreshka.feed_service.internal.configs.SecurityConfig;
import com.matreshka.feed_service.internal.infrastructure.security.port.IJwtProvider;
import com.matreshka.feed_service.internal.middlewares.AuthFilter;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(LikeController.class)
@Import({SecurityConfig.class, AuthFilter.class, FeedAdvice.class})
class LikeControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean ILikeService likeService;
    @MockitoBean IJwtProvider jwtProvider;

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    private final Cookie auth = new Cookie("access_token", "jwt");

    private void authenticate() {
        when(jwtProvider.isValidToken("jwt")).thenReturn(true);
        when(jwtProvider.extractUserId("jwt")).thenReturn("user-1");
    }

    @Test
    void likeDelegatesWithAuthenticatedUser() throws Exception {
        authenticate();

        mockMvc.perform(post("/api/feed/like").cookie(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoId\":\"v\"}"))
                .andExpect(status().isNoContent());

        verify(likeService).like("user-1", new LikeRequestDTO("v"));
    }

    @Test
    void unlikeDelegatesWithAuthenticatedUser() throws Exception {
        authenticate();

        mockMvc.perform(post("/api/feed/unlike").cookie(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoId\":\"v\"}"))
                .andExpect(status().isNoContent());

        verify(likeService).unlike("user-1", new LikeRequestDTO("v"));
    }

    @Test
    void likeAndUnlikeRequireAuthentication() throws Exception {
        mockMvc.perform(post("/api/feed/like")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoId\":\"v\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/feed/unlike")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoId\":\"v\"}"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(likeService);
    }

    @Test
    void likeByUnknownUserIsNotFound() throws Exception {
        authenticate();
        doThrow(new NotFoundException("Пользователь не найден"))
                .when(likeService).like("user-1", new LikeRequestDTO("v"));

        mockMvc.perform(post("/api/feed/like").cookie(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoId\":\"v\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void likeWithBlankVideoIdIsBadRequest() throws Exception {
        authenticate();

        mockMvc.perform(post("/api/feed/like").cookie(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoId\":\"\"}"))
                .andExpect(status().isBadRequest());

        verify(likeService, never()).like(any(), any());
    }

    @Test
    void likeCountIsPublicAndReturnsServiceValue() throws Exception {
        when(likeService.getLikesCount("v")).thenReturn(7L);

        mockMvc.perform(get("/api/feed/like-count").param("videoId", "v"))
                .andExpect(status().isOk())
                .andExpect(content().string("7"));
    }

    @Test
    void invalidVideoIdMapsToBadRequestWithoutTraceData() throws Exception {
        MDC.put("traceId", "trace-1");
        MDC.put("spanId", "span-1");
        when(likeService.getLikesCount("bad")).thenThrow(new IllegalArgumentException("Invalid UUID string: bad"));

        mockMvc.perform(get("/api/feed/like-count").param("videoId", "bad"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Некорректный запрос"))
                .andExpect(content().string(not(containsString("trace-1"))))
                .andExpect(content().string(not(containsString("span-1"))))
                .andExpect(header().doesNotExist("traceparent"))
                .andExpect(header().doesNotExist("b3"));
    }

    @Test
    void likeCountWithoutVideoIdIsBadRequest() throws Exception {
        mockMvc.perform(get("/api/feed/like-count"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Некорректный запрос"));
    }
}
