package com.matreshka.media_service.application;

import com.matreshka.media_service.application.port.IS3Service;
import com.matreshka.media_service.delivery.broker.dto.MediaDeleteEvent;
import com.matreshka.media_service.delivery.http.dto.MediaCreateRequestDTO;
import com.matreshka.media_service.delivery.http.dto.MediaResponseDTO;
import com.matreshka.media_service.delivery.http.dto.CompletedPartDTO;
import com.matreshka.media_service.delivery.http.dto.UploadAbortRequestDTO;
import com.matreshka.media_service.delivery.http.dto.UploadCompleteRequestDTO;
import com.matreshka.media_service.delivery.http.dto.UploadInitRequestDTO;
import com.matreshka.media_service.delivery.http.dto.UploadInitResponseDTO;
import com.matreshka.media_service.internal.domain.MEDIA_TYPE;
import com.matreshka.media_service.internal.domain.MediaStatus;
import com.matreshka.media_service.internal.infrastructure.exception.ForbiddenException;
import com.matreshka.media_service.internal.infrastructure.persistence.MediaEntity;
import com.matreshka.media_service.internal.infrastructure.persistence.UserEntity;
import com.matreshka.media_service.internal.infrastructure.persistence.mapper.IMediaMapper;
import com.matreshka.media_service.internal.repo.IMediaRepo;
import com.matreshka.media_service.internal.repo.IUserRepo;
import org.apache.coyote.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MediaServiceTest {

    @Mock
    private IS3Service s3Service;
    @Mock
    private IMediaRepo mediaRepo;
    @Mock
    private IMediaMapper mediaMapper;
    @Mock
    private IUserRepo userRepo;

    @InjectMocks
    private MediaService mediaService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(mediaService, "partSize", 10L);
        ReflectionTestUtils.setField(mediaService, "maxSize", 100L);
    }

    @ParameterizedTest
    @CsvSource({
            "video/mp4, videos, mp4",
            "image/png, photos, png",
            "review/jpeg, review_photo, jpeg",
            "plain, photos, bin"
    })
    void initiateUploadBuildsKeyFromContentType(String type, String folder, String extension) throws Exception {
        when(s3Service.createMultipartUpload(anyString(), eq(type))).thenReturn("up-1");
        when(s3Service.presignUploadPart(anyString(), eq("up-1"), anyInt())).thenReturn("https://part");

        UploadInitResponseDTO response = mediaService.initiateUpload("u1", new UploadInitRequestDTO("f", type, 5));

        assertThat(response.s3Key()).matches("u1/" + folder + "/[0-9a-f-]{36}\\." + extension);
        assertThat(response.uploadId()).isEqualTo("up-1");
        verify(s3Service).createMultipartUpload(response.s3Key(), type);
    }

    @Test
    void initiateUploadPresignsOneUrlPerPart() throws Exception {
        when(s3Service.createMultipartUpload(anyString(), anyString())).thenReturn("up-1");
        when(s3Service.presignUploadPart(anyString(), eq("up-1"), anyInt()))
                .thenAnswer(inv -> "https://part/" + inv.getArgument(2));

        UploadInitResponseDTO response = mediaService.initiateUpload("u1", new UploadInitRequestDTO("f", "video/mp4", 25));

        assertThat(response.partSize()).isEqualTo(10);
        assertThat(response.parts()).extracting(part -> part.partNumber()).containsExactly(1, 2, 3);
        assertThat(response.parts()).extracting(part -> part.url())
                .containsExactly("https://part/1", "https://part/2", "https://part/3");
    }

    @Test
    void initiateUploadRejectsTooLargeFile() {
        assertThatThrownBy(() -> mediaService.initiateUpload("u1", new UploadInitRequestDTO("f", "video/mp4", 101)))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(s3Service);
    }

    @Test
    void completeUploadDelegatesToS3() throws Exception {
        List<CompletedPartDTO> parts = List.of(new CompletedPartDTO(2, "e2"), new CompletedPartDTO(1, "e1"));

        mediaService.completeUpload("u1", new UploadCompleteRequestDTO("u1/videos/a.mp4", "up-1", parts));

        verify(s3Service).completeMultipartUpload("u1/videos/a.mp4", "up-1", parts);
    }

    @Test
    void completeUploadRejectsForeignKey() {
        UploadCompleteRequestDTO dto = new UploadCompleteRequestDTO("u2/videos/a.mp4", "up-1", List.of(new CompletedPartDTO(1, "e1")));

        assertThatThrownBy(() -> mediaService.completeUpload("u1", dto)).isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(s3Service);
    }

    @Test
    void completeUploadRejectsDuplicatePartNumbers() {
        UploadCompleteRequestDTO dto = new UploadCompleteRequestDTO("u1/videos/a.mp4", "up-1",
                List.of(new CompletedPartDTO(1, "e1"), new CompletedPartDTO(1, "e2")));

        assertThatThrownBy(() -> mediaService.completeUpload("u1", dto)).isInstanceOf(BadRequestException.class);
        verifyNoInteractions(s3Service);
    }

    @Test
    void abortUploadDelegatesForOwnKeyOnly() {
        mediaService.abortUpload("u1", new UploadAbortRequestDTO("u1/videos/a.mp4", "up-1"));
        verify(s3Service).abortMultipartUpload("u1/videos/a.mp4", "up-1");

        assertThatThrownBy(() -> mediaService.abortUpload("u1", new UploadAbortRequestDTO("u2/videos/a.mp4", "up-2")))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void createRejectsEmptyList() {
        assertThatThrownBy(() -> mediaService.create(List.of(), "u1"))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(mediaRepo, userRepo);
    }

    @Test
    @SuppressWarnings("unchecked")
    void createAssignsUserAndPersistsMedia() throws Exception {
        UserEntity user = new UserEntity("u1", null);
        MediaCreateRequestDTO dto = request("u1/videos/a.mp4");
        MediaResponseDTO responseDTO = response("u1/videos/a.mp4");
        when(userRepo.findById("u1")).thenReturn(Optional.of(user));
        when(mediaMapper.toEntity(dto)).thenReturn(new MediaEntity());
        when(mediaRepo.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        when(mediaMapper.toResponseDTO(any())).thenReturn(responseDTO);
        when(s3Service.publicUrl("u1/videos/a.mp4")).thenReturn("https://s3/bucket/u1/videos/a.mp4");

        List<MediaResponseDTO> result = mediaService.create(List.of(dto), "u1");

        assertThat(result).containsExactly(responseDTO);
        ArgumentCaptor<List<MediaEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(mediaRepo).saveAll(captor.capture());
        MediaEntity saved = captor.getValue().getFirst();
        assertThat(saved.getUser()).isSameAs(user);
        assertThat(saved.getS3Key()).isEqualTo("u1/videos/a.mp4");
        assertThat(saved.getCdnUrl()).isEqualTo("https://s3/bucket/u1/videos/a.mp4");
        assertThat(saved.getFileName()).isNotBlank();
        assertThat(saved.getPublishedAt()).isNotNull();
        verify(userRepo, never()).save(any());
    }

    @Test
    void createMarksVideosThatNeedConversionAsProcessing() throws Exception {
        MediaEntity mov = new MediaEntity();
        mov.setType(MEDIA_TYPE.VIDEOS);
        mov.setFileExtension("quicktime");
        MediaEntity mp4 = new MediaEntity();
        mp4.setType(MEDIA_TYPE.VIDEOS);
        mp4.setFileExtension("mp4");
        MediaCreateRequestDTO movDto = request("u1/videos/a.mov");
        MediaCreateRequestDTO mp4Dto = request("u1/videos/b.mp4");
        when(userRepo.findById("u1")).thenReturn(Optional.of(new UserEntity("u1", null)));
        when(mediaMapper.toEntity(movDto)).thenReturn(mov);
        when(mediaMapper.toEntity(mp4Dto)).thenReturn(mp4);
        when(mediaRepo.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        mediaService.create(List.of(movDto, mp4Dto), "u1");

        assertThat(mov.getStatus()).isEqualTo(MediaStatus.PROCESSING);
        assertThat(mp4.getStatus()).isEqualTo(MediaStatus.READY);
    }

    @Test
    void createRegistersUnknownUser() throws Exception {
        MediaCreateRequestDTO dto = request("u2/k");
        when(userRepo.findById("u2")).thenReturn(Optional.empty());
        when(userRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(mediaMapper.toEntity(dto)).thenReturn(new MediaEntity());
        when(mediaRepo.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        mediaService.create(List.of(dto), "u2");

        ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepo).save(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo("u2");
    }

    @Test
    void createRejectsKeyOutsideCallersFolder() {
        assertThatThrownBy(() -> mediaService.create(List.of(request("u2/videos/a.mp4")), "u1"))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(mediaRepo);
    }

    @Test
    void createWrapsPersistenceFailure() {
        MediaCreateRequestDTO dto = request("u1/k");
        when(userRepo.findById("u1")).thenReturn(Optional.of(new UserEntity("u1", null)));
        when(mediaMapper.toEntity(dto)).thenReturn(new MediaEntity());
        when(mediaRepo.saveAll(any())).thenThrow(new IllegalStateException("db down"));

        assertThatThrownBy(() -> mediaService.create(List.of(dto), "u1"))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Внутренняя ошибка сервера");
    }

    @Test
    void getUserMediaByTypeMapsRepositoryResult() {
        MediaEntity entity = new MediaEntity();
        MediaResponseDTO dto = response("k");
        when(mediaRepo.findAllByParams(MEDIA_TYPE.PHOTOS, "u1")).thenReturn(List.of(entity));
        when(mediaMapper.toResponseDTO(entity)).thenReturn(dto);

        assertThat(mediaService.getUserMediaByType("u1", MEDIA_TYPE.PHOTOS)).containsExactly(dto);
    }

    @Test
    void deleteByEventIdRemovesEntityAndS3Object() {
        UUID id = UUID.randomUUID();
        MediaEntity entity = entity("u1/videos/a.mp4");
        when(mediaRepo.findById(id)).thenReturn(Optional.of(entity));

        mediaService.deleteVideo(new MediaDeleteEvent(id, "ignored"));

        verify(mediaRepo).delete(entity);
        verify(s3Service).deleteObject("u1/videos/a.mp4");
        verify(mediaRepo, never()).findByS3Key(anyString());
    }

    @Test
    void deleteByEventS3KeyWhenIdMissing() {
        MediaEntity entity = entity("k");
        when(mediaRepo.findByS3Key("k")).thenReturn(Optional.of(entity));

        mediaService.deleteVideo(new MediaDeleteEvent(null, "k"));

        verify(mediaRepo).delete(entity);
        verify(s3Service).deleteObject("k");
    }

    @Test
    void deleteByEventFailsWhenMediaNotFound() {
        UUID id = UUID.randomUUID();
        when(mediaRepo.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> mediaService.deleteVideo(new MediaDeleteEvent(id, null)))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Не удалось удалить видео");
        verifyNoInteractions(s3Service);
    }

    @Test
    void deleteByEventStillRemovesS3ObjectWhenRowAlreadyDeleted() {
        UUID id = UUID.randomUUID();
        when(mediaRepo.findById(id)).thenReturn(Optional.empty());

        mediaService.deleteVideo(new MediaDeleteEvent(id, "k"));

        verify(mediaRepo, never()).delete(any());
        verify(s3Service).deleteObject("k");
    }

    @Test
    void deleteByEventFallsBackToS3KeyWhenIdMatchesNothing() {
        UUID id = UUID.randomUUID();
        MediaEntity entity = entity("k");
        when(mediaRepo.findById(id)).thenReturn(Optional.empty());
        when(mediaRepo.findByS3Key("k")).thenReturn(Optional.of(entity));

        mediaService.deleteVideo(new MediaDeleteEvent(id, "k"));

        verify(mediaRepo).delete(entity);
        verify(s3Service).deleteObject("k");
    }

    @Test
    void deleteByS3KeyDelegatesToRepoForOwner() {
        MediaEntity owned = entity("u1/videos/a.mp4");
        owned.setUser(new UserEntity("u1", null));
        when(mediaRepo.findByS3Key("u1/videos/a.mp4")).thenReturn(Optional.of(owned));

        mediaService.deleteVideo("u1", "u1/videos/a.mp4");

        verify(mediaRepo).deleteByS3Key("u1/videos/a.mp4");
    }

    @Test
    void deleteByS3KeyRejectsForeignKey() {
        assertThatThrownBy(() -> mediaService.deleteVideo("u1", "u2/videos/a.mp4")).isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(mediaRepo);
    }

    @Test
    void deleteByS3KeyRejectsMediaOwnedByAnotherUser() {
        MediaEntity foreign = entity("u1/videos/a.mp4");
        foreign.setUser(new UserEntity("u2", null));
        when(mediaRepo.findByS3Key("u1/videos/a.mp4")).thenReturn(Optional.of(foreign));

        assertThatThrownBy(() -> mediaService.deleteVideo("u1", "u1/videos/a.mp4")).isInstanceOf(ForbiddenException.class);
        verify(mediaRepo, never()).deleteByS3Key(anyString());
    }

    private static MediaEntity entity(String s3Key) {
        MediaEntity entity = new MediaEntity();
        entity.setS3Key(s3Key);
        return entity;
    }

    private static MediaCreateRequestDTO request(String s3Key) {
        return new MediaCreateRequestDTO("a.mp4", s3Key, "https://cdn/a.mp4", "video/mp4", "VIDEOS", "t", "d", "mp4", "ad1");
    }

    private static MediaResponseDTO response(String s3Key) {
        return new MediaResponseDTO("1", "a.mp4", "d", "mp4", s3Key, null, null, "VIDEOS", "video/mp4", "u1", "t", "ad1");
    }
}
