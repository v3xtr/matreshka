package com.matreshka.feed_service.delivery.http;

import com.matreshka.feed_service.application.port.IVideoService;
import com.matreshka.feed_service.delivery.broker.dto.MediaDeleteEvent;
import com.matreshka.feed_service.delivery.broker.port.IBrokerProducer;
import com.matreshka.feed_service.delivery.http.dto.DeleteVideoRequestDTO;
import com.matreshka.feed_service.delivery.http.dto.VideoRequestDTO;
import com.matreshka.feed_service.internal.ForbiddenException;
import com.matreshka.feed_service.internal.NotFoundException;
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
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Неверный формат идентификатора видео"));
    }

    @Test
    void markAsFavoriteForUnknownUserIsNotFound() throws Exception {
        doThrow(new NotFoundException("Пользователь не найден"))
                .when(videoService).markAsFavorite("user-1", videoId);

        mockMvc.perform(post("/api/feed/video/mark-as-favorite").cookie(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoId\":\"" + videoId + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(content().string("Пользователь не найден"));
    }

    @Test
    void markAsFavoriteRejectsBlankVideoId() throws Exception {
        mockMvc.perform(post("/api/feed/video/mark-as-favorite").cookie(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoId\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Идентификатор видео не может быть пустым"));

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
        when(videoService.getVideo("user-1", videoId)).thenThrow(new NotFoundException("Видео не найдено"));

        mockMvc.perform(get("/api/feed/video/{id}", videoId).cookie(auth))
                .andExpect(status().isNotFound())
                .andExpect(content().string("Видео не найдено"))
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
                .andExpect(content().string("Внутренняя ошибка сервера"))
                .andExpect(content().string(not(containsString("boom"))))
                .andExpect(content().string(not(containsString("traceId"))));
    }

    @Test
    void welcomeFeedIsPublic() throws Exception {
        mockMvc.perform(get("/api/feed/video/welcome-feed").param("page", "1").param("size", "2"))
                .andExpect(status().isOk());

        verify(videoService).getVideosWelcome(argThat(r -> r.page() == 1 && r.size() == 2));
    }

    @Test
    void deleteMissingVideoIsNotFound() throws Exception {
        when(videoService.deleteVideo(any(DeleteVideoRequestDTO.class), eq("user-1")))
                .thenThrow(new NotFoundException("Не найдено"));

        mockMvc.perform(delete("/api/feed/video").cookie(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"" + videoId + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(content().string("Не найдено"));

        verifyNoInteractions(brokerProducer);
    }

    @Test
    void nonUuidVideoIdIsBadRequest() throws Exception {
        mockMvc.perform(get("/api/feed/video/{id}", "not-a-uuid").cookie(auth))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Некорректный запрос"));

        verifyNoInteractions(videoService);
    }

    @Test
    void unknownPathIsNotFound() throws Exception {
        mockMvc.perform(get("/api/feed/video/a/b").cookie(auth))
                .andExpect(status().isNotFound())
                .andExpect(content().string("Не найдено"));
    }

    @Test
    void unsupportedMethodIsMethodNotAllowed() throws Exception {
        mockMvc.perform(put("/api/feed/video/add-view").cookie(auth))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().string("Метод не поддерживается"));
    }

    @Test
    void addViewRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/feed/video/add-view")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"someone-else\",\"videoId\":\"" + videoId + "\"}"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(videoService);
    }

    @Test
    void addViewIgnoresUserIdFromBody() throws Exception {
        mockMvc.perform(post("/api/feed/video/add-view").cookie(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"someone-else\",\"videoId\":\"" + videoId + "\"}"))
                .andExpect(status().isNoContent());

        verify(videoService).addView(new VideoRequestDTO("user-1", videoId.toString()));
    }

    @Test
    void userViewsReturnsOnlyCallersHistory() throws Exception {
        mockMvc.perform(get("/api/feed/video/user-views").param("userId", "someone-else").cookie(auth))
                .andExpect(status().isOk());

        verify(videoService).getUserViews("user-1");
        verify(videoService, never()).getUserViews("someone-else");
    }

    @Test
    void userViewsRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/feed/video/user-views").param("userId", "user-1"))
                .andExpect(status().isUnauthorized());
    }
}
