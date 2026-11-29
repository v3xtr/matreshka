package com.matreshka.feed_service.delivery.http;

import com.matreshka.feed_service.application.port.IVideoService;
import com.matreshka.feed_service.delivery.broker.dto.MediaDeleteEvent;
import com.matreshka.feed_service.delivery.broker.port.IBrokerProducer;
import com.matreshka.feed_service.delivery.http.dto.DeleteVideoRequestDTO;
import com.matreshka.feed_service.internal.ForbiddenException;
import com.matreshka.feed_service.internal.configs.SecurityConfig;
import com.matreshka.feed_service.internal.infrastructure.persistence.VideoEntity;
import com.matreshka.feed_service.internal.infrastructure.security.port.IJwtProvider;
import com.matreshka.feed_service.internal.middlewares.AuthFilter;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(VideoController.class)
@Import({SecurityConfig.class, AuthFilter.class, FeedAdvice.class})
class VideoControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean IVideoService videoService;
    @MockitoBean IBrokerProducer brokerProducer;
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

    @Test
    void markAsFavoriteUsesAuthenticatedUser() throws Exception {
        mockMvc.perform(post("/api/feed/video/mark-as-favorite").cookie(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoId\":\"" + videoId + "\"}"))
                .andExpect(status().isNoContent());

        verify(videoService).markAsFavorite("user-1", videoId);
    }

    @Test
    void markAsFavoriteRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/feed/video/mark-as-favorite")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoId\":\"" + videoId + "\"}"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(videoService);
    }

    @Test
    void markAsFavoriteRejectsInvalidUuid() throws Exception {
        mockMvc.perform(post("/api/feed/video/mark-as-favorite").cookie(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoId\":\"nope\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void markAsFavoriteForUnknownUserIsNotFound() throws Exception {
        doThrow(new IllegalArgumentException("Пользователь не найден: user-1"))
                .when(videoService).markAsFavorite("user-1", videoId);

        mockMvc.perform(post("/api/feed/video/mark-as-favorite").cookie(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoId\":\"" + videoId + "\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void markAsFavoriteRejectsBlankVideoId() throws Exception {
        mockMvc.perform(post("/api/feed/video/mark-as-favorite").cookie(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoId\":\"\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(videoService);
    }

    @Test
    void deleteVideoPublishesMediaDeletedEvent() throws Exception {
        VideoEntity deleted = VideoEntity.builder().id(videoId).s3Key("key").build();
        when(videoService.deleteVideo(any(DeleteVideoRequestDTO.class), eq("user-1"))).thenReturn(deleted);

        mockMvc.perform(delete("/api/feed/video").cookie(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"" + videoId + "\",\"s3Key\":\"key\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").exists());

        verify(brokerProducer).publishMediaDeleted(new MediaDeleteEvent(videoId, "key"));
    }

    @Test
    void deleteVideoOfAnotherUserIsForbiddenAndNotPublished() throws Exception {
        when(videoService.deleteVideo(any(DeleteVideoRequestDTO.class), eq("user-1")))
                .thenThrow(new ForbiddenException("forbidden"));

        mockMvc.perform(delete("/api/feed/video").cookie(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"" + videoId + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(content().string("forbidden"));

        verifyNoInteractions(brokerProducer);
    }

    @Test
    void missingVideoMapsToNotFoundWithoutLeakingTraceContext() throws Exception {
        MDC.put("traceId", "trace-1");
        MDC.put("spanId", "span-1");
        when(videoService.getVideo("user-1", videoId)).thenThrow(new IllegalArgumentException("missing"));

        mockMvc.perform(get("/api/feed/video/{id}", videoId).cookie(auth))
                .andExpect(status().isNotFound())
                .andExpect(content().string("missing"))
                .andExpect(content().string(not(containsString("trace-1"))))
                .andExpect(content().string(not(containsString("span-1"))))
                .andExpect(header().doesNotExist("traceparent"))
                .andExpect(header().doesNotExist("X-Trace-Id"))
                .andExpect(header().doesNotExist("b3"));
    }

    @Test
    void unexpectedFailureMapsToInternalServerError() throws Exception {
        when(videoService.getVideo("user-1", videoId)).thenThrow(new IllegalStateException("boom"));

        mockMvc.perform(get("/api/feed/video/{id}", videoId).cookie(auth))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("boom"))))
                .andExpect(content().string(not(containsString("traceId"))));
    }

    @Test
    void welcomeFeedIsPublic() throws Exception {
        mockMvc.perform(get("/api/feed/video/welcome-feed").param("page", "1").param("size", "2"))
                .andExpect(status().isOk());

        verify(videoService).getVideosWelcome(argThat(r -> r.page() == 1 && r.size() == 2));
    }
}
