package com.matreshka.media_service.delivery.http;

import com.matreshka.media_service.application.port.IMediaService;
import com.matreshka.media_service.delivery.broker.dto.MediaDeleteEvent;
import com.matreshka.media_service.delivery.broker.port.IBrokerProducer;
import com.matreshka.media_service.delivery.http.dto.MediaResponseDTO;
import com.matreshka.media_service.delivery.http.dto.CompletedPartDTO;
import com.matreshka.media_service.delivery.http.dto.UploadAbortRequestDTO;
import com.matreshka.media_service.delivery.http.dto.UploadCompleteRequestDTO;
import com.matreshka.media_service.delivery.http.dto.UploadInitRequestDTO;
import com.matreshka.media_service.delivery.http.dto.UploadInitResponseDTO;
import com.matreshka.media_service.delivery.http.dto.UploadPartUrlDTO;
import com.matreshka.media_service.internal.infrastructure.exception.ForbiddenException;
import com.matreshka.media_service.internal.configs.SecurityConfig;
import com.matreshka.media_service.internal.domain.MEDIA_TYPE;
import com.matreshka.media_service.internal.infrastructure.security.port.IJwtProvider;
import jakarta.servlet.http.Cookie;
import org.apache.coyote.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(MediaController.class)
@Import(SecurityConfig.class)
class MediaControllerTest {

    private static final Cookie AUTH = new Cookie("access_token", "tok");
    private static final String BODY = """
            [{"filename":"a","s3Key":"k","url":"u","mimeType":"m","type":"VIDEOS","title":"t","description":"d","extension":"mp4","advertId":"ad"}]
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private IMediaService mediaService;
    @MockitoBean
    private IBrokerProducer brokerProducer;
    @MockitoBean
    private IJwtProvider jwtProvider;

    @BeforeEach
    void setUp() {
        when(jwtProvider.isValidToken("tok")).thenReturn(true);
        when(jwtProvider.extractUserId("tok")).thenReturn("u1");
    }

    @Test
    void initiateUploadUsesAuthenticatedUser() throws Exception {
        when(mediaService.initiateUpload(eq("u1"), any(UploadInitRequestDTO.class)))
                .thenReturn(new UploadInitResponseDTO("up-1", "u1/videos/x.mp4", 10, List.of(new UploadPartUrlDTO(1, "https://part/1"))));

        mockMvc.perform(post("/api/media/uploads").cookie(AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fileName\":\"x.mp4\",\"type\":\"video/mp4\",\"size\":5}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.uploadId").value("up-1"))
                .andExpect(jsonPath("$.s3Key").value("u1/videos/x.mp4"))
                .andExpect(jsonPath("$.partSize").value(10))
                .andExpect(jsonPath("$.parts[0].partNumber").value(1))
                .andExpect(jsonPath("$.parts[0].url").value("https://part/1"));
    }

    @Test
    void initiateUploadWithoutTokenIsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/media/uploads")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"video/mp4\",\"size\":5}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().string("Требуется авторизация"));
        verifyNoInteractions(mediaService);
    }

    @Test
    void initiateUploadWithInvalidBodyReturnsRussianValidationMessage() throws Exception {
        mockMvc.perform(post("/api/media/uploads").cookie(AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"video/mp4\",\"size\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Размер файла должен быть больше нуля"));
        verifyNoInteractions(mediaService);
    }

    @Test
    void completeUploadPassesPartsToService() throws Exception {
        mockMvc.perform(post("/api/media/uploads/complete").cookie(AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"s3Key\":\"u1/videos/x.mp4\",\"uploadId\":\"up-1\",\"parts\":[{\"partNumber\":1,\"eTag\":\"e1\"}]}"))
                .andExpect(status().isNoContent());

        verify(mediaService).completeUpload("u1",
                new UploadCompleteRequestDTO("u1/videos/x.mp4", "up-1", List.of(new CompletedPartDTO(1, "e1"))));
    }

    @Test
    void completeUploadWithoutPartsIsBadRequest() throws Exception {
        mockMvc.perform(post("/api/media/uploads/complete").cookie(AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"s3Key\":\"u1/videos/x.mp4\",\"uploadId\":\"up-1\",\"parts\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Не переданы части файла"));
    }

    @Test
    void abortUploadDelegatesToService() throws Exception {
        mockMvc.perform(post("/api/media/uploads/abort").cookie(AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"s3Key\":\"u1/videos/x.mp4\",\"uploadId\":\"up-1\"}"))
                .andExpect(status().isNoContent());

        verify(mediaService).abortUpload("u1", new UploadAbortRequestDTO("u1/videos/x.mp4", "up-1"));
    }

    @Test
    void createWithoutTokenIsUnauthorizedWithoutLeakingTrace() throws Exception {
        MDC.put("traceId", "trace-1");
        MDC.put("spanId", "span-1");
        try {
            mockMvc.perform(post("/api/media/create").contentType(MediaType.APPLICATION_JSON).content(BODY))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().string("Требуется авторизация"))
                    .andExpect(header().doesNotExist("X-Trace-Id"))
                    .andExpect(header().doesNotExist("traceparent"))
                    .andExpect(header().doesNotExist("b3"));
        } finally {
            MDC.clear();
        }
        verifyNoInteractions(mediaService, brokerProducer);
    }

    @Test
    void createPublishesOnlyVideos() throws Exception {
        MediaResponseDTO video = media("VIDEOS");
        MediaResponseDTO photo = media("PHOTOS");
        when(mediaService.create(anyList(), eq("u1"))).thenReturn(List.of(video, photo));

        mockMvc.perform(post("/api/media/create").cookie(AUTH).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(2));

        verify(brokerProducer).publishMedia(List.of(video));
    }

    @Test
    void createWithoutVideosDoesNotPublish() throws Exception {
        when(mediaService.create(anyList(), eq("u1"))).thenReturn(List.of(media("PHOTOS")));

        mockMvc.perform(post("/api/media/create").cookie(AUTH).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated());

        verifyNoInteractions(brokerProducer);
    }

    @Test
    void emptyCreateIsBadRequest() throws Exception {
        when(mediaService.create(anyList(), eq("u1"))).thenThrow(new BadRequestException("empty"));

        mockMvc.perform(post("/api/media/create").cookie(AUTH).contentType(MediaType.APPLICATION_JSON).content("[]"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("empty"));
    }

    @Test
    void getUserMediaResolvesTypeCaseInsensitively() throws Exception {
        when(mediaService.getUserMediaByType("u1", MEDIA_TYPE.PHOTOS)).thenReturn(List.of(media("PHOTOS")));

        mockMvc.perform(get("/api/media/photos").cookie(AUTH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].type").value("PHOTOS"));
    }

    @Test
    void unknownTypeIsBadRequest() throws Exception {
        mockMvc.perform(get("/api/media/audio").cookie(AUTH))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Некорректный запрос"));
    }

    @Test
    void unknownPathIsNotFound() throws Exception {
        mockMvc.perform(get("/api/media/a/b").cookie(AUTH))
                .andExpect(status().isNotFound())
                .andExpect(content().string("Не найдено"));
    }

    @Test
    void unsupportedMethodIsMethodNotAllowed() throws Exception {
        mockMvc.perform(put("/api/media/uploads").cookie(AUTH))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().string("Метод не поддерживается"));
    }

    @Test
    void videosWithoutUserIdIsBadRequest() throws Exception {
        mockMvc.perform(get("/api/media/videos").param("other", "x").cookie(AUTH))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Некорректный запрос"));
    }

    @Test
    void deleteWithNonUuidIdIsBadRequest() throws Exception {
        mockMvc.perform(delete("/api/media").param("s3Key", "u1/k").param("id", "nope").cookie(AUTH))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Некорректный запрос"));
    }

    @Test
    void videosByUserIdUsesRequestParam() throws Exception {
        when(mediaService.getUserMediaByType("u9", MEDIA_TYPE.VIDEOS)).thenReturn(List.of());

        mockMvc.perform(get("/api/media/videos").param("userId", "u9"))
                .andExpect(status().isOk());

        verify(mediaService).getUserMediaByType("u9", MEDIA_TYPE.VIDEOS);
    }

    @Test
    void deleteRemovesAndPublishesEvent() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(delete("/api/media").cookie(AUTH).param("s3Key", "k").param("id", id.toString()))
                .andExpect(status().isOk());

        verify(mediaService).deleteVideo("u1", "k");
        verify(brokerProducer).deleteMedia(new MediaDeleteEvent(id, "k"));
    }

    @Test
    void deleteOfForeignMediaIsForbiddenAndNotPublished() throws Exception {
        doThrow(new ForbiddenException("Доступ запрещён")).when(mediaService).deleteVideo("u1", "u2/k");

        mockMvc.perform(delete("/api/media").cookie(AUTH).param("s3Key", "u2/k").param("id", UUID.randomUUID().toString()))
                .andExpect(status().isForbidden())
                .andExpect(content().string("Доступ запрещён"));

        verifyNoInteractions(brokerProducer);
    }

    @Test
    void deleteWithoutTokenIsUnauthorized() throws Exception {
        mockMvc.perform(delete("/api/media").param("s3Key", "u1/k").param("id", UUID.randomUUID().toString()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(mediaService, brokerProducer);
    }

    private static MediaResponseDTO media(String type) {
        return new MediaResponseDTO(UUID.randomUUID().toString(), "f", "d", "mp4", "k", null, null, type, "m", "u1", "t", "ad");
    }
}
