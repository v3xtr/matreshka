package com.matreshka.feed_service.delivery.http;

import com.matreshka.feed_service.application.port.ILikeService;
import com.matreshka.feed_service.delivery.http.dto.LikeRequestDTO;
import com.matreshka.feed_service.internal.configs.SecurityConfig;
import com.matreshka.feed_service.internal.infrastructure.security.port.IJwtProvider;
import com.matreshka.feed_service.internal.middlewares.AuthFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.verify;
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

    @Test
    void likeIsPublicAndDelegatesToService() throws Exception {
        mockMvc.perform(post("/api/feed/like")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoId\":\"v\"}"))
                .andExpect(status().isNoContent());

        verify(likeService).like(new LikeRequestDTO("v"));
    }

    @Test
    void unlikeDelegatesToService() throws Exception {
        mockMvc.perform(post("/api/feed/unlike")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoId\":\"v\"}"))
                .andExpect(status().isNoContent());

        verify(likeService).unlike(new LikeRequestDTO("v"));
    }

    @Test
    void likeCountReturnsServiceValue() throws Exception {
        when(likeService.getLikesCount("v")).thenReturn(7L);

        mockMvc.perform(get("/api/feed/like-count").contentType(MediaType.TEXT_PLAIN).content("v"))
                .andExpect(status().isOk())
                .andExpect(content().string("7"));
    }

    @Test
    void invalidVideoIdMapsToNotFoundWithoutTraceData() throws Exception {
        MDC.put("traceId", "trace-1");
        MDC.put("spanId", "span-1");
        when(likeService.getLikesCount("bad")).thenThrow(new IllegalArgumentException("Invalid UUID string: bad"));

        mockMvc.perform(get("/api/feed/like-count").contentType(MediaType.TEXT_PLAIN).content("bad"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(not(containsString("trace-1"))))
                .andExpect(content().string(not(containsString("span-1"))))
                .andExpect(header().doesNotExist("traceparent"))
                .andExpect(header().doesNotExist("b3"));
    }
}
