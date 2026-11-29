package com.matreshka.feed_service.application;

import com.matreshka.feed_service.delivery.broker.dto.MediaDeleteEvent;
import com.matreshka.feed_service.delivery.broker.dto.MediaEvent;
import com.matreshka.feed_service.delivery.http.dto.DeleteVideoRequestDTO;
import com.matreshka.feed_service.delivery.http.dto.VideoRequestDTO;
import com.matreshka.feed_service.delivery.http.dto.VideoShortRequestDTO;
import com.matreshka.feed_service.internal.ForbiddenException;
import com.matreshka.feed_service.internal.infrastructure.mapper.IUserMapper;
import com.matreshka.feed_service.internal.infrastructure.mapper.IVideoMapper;
import com.matreshka.feed_service.internal.infrastructure.persistence.FavoriteVideo;
import com.matreshka.feed_service.internal.infrastructure.persistence.UserEntity;
import com.matreshka.feed_service.internal.infrastructure.persistence.VideoEntity;
import com.matreshka.feed_service.internal.infrastructure.persistence.ViewEntity;
import com.matreshka.feed_service.internal.repo.IFavoriteVideoRepo;
import com.matreshka.feed_service.internal.repo.IUserRepo;
import com.matreshka.feed_service.internal.repo.IVideoRepo;
import com.matreshka.feed_service.internal.repo.IViewRepo;
import com.matreshka.feed_service.internal.repo.port.IVideoCacheRepo;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VideoServiceTest {

    @Mock IVideoRepo videoRepo;
    @Mock IVideoMapper videoMapper;
    @Mock IUserMapper userMapper;
    @Mock IUserRepo userRepo;
    @Mock IFavoriteVideoRepo favoriteVideoRepo;
    @Mock IVideoCacheRepo videoCacheRepo;
    @Mock IViewRepo viewRepo;
    @InjectMocks VideoService videoService;

    private final UUID videoId = UUID.randomUUID();
    private final UserEntity owner = UserEntity.builder().id("owner").build();

    private MediaEvent mediaEvent() {
        return new MediaEvent(videoId.toString(), "f", "d", "mp4", "key", "cdn", "thumb", "video", "video/mp4", "owner", "t", null);
    }

    @Test
    void processMediaSkipsEventWithoutUser() {
        videoService.processMedia(new MediaEvent(videoId.toString(), null, null, null, null, "url",
                null, null, null, null, null, null));

        verifyNoInteractions(videoRepo, userRepo);
    }

    @Test
    void processMediaSkipsExistingVideo() {
        when(videoRepo.existsById(videoId)).thenReturn(true);

        videoService.processMedia(mediaEvent());

        verify(videoRepo, never()).save(any());
    }

    @Test
    void processMediaFailsForUnknownUser() {
        when(userRepo.findById("owner")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> videoService.processMedia(mediaEvent()))
                .isInstanceOf(IllegalArgumentException.class);
        verify(videoRepo, never()).save(any());
    }

    @Test
    void processMediaSavesVideoLinkedToUser() {
        VideoEntity video = VideoEntity.builder().id(videoId).build();
        when(userRepo.findById("owner")).thenReturn(Optional.of(owner));
        when(videoMapper.toEntity(any(MediaEvent.class))).thenReturn(video);

        videoService.processMedia(mediaEvent());

        assertThat(video.getUser()).isSameAs(owner);
        verify(videoRepo).save(video);
    }

    @Test
    void getVideoThrowsWhenMissing() {
        assertThatThrownBy(() -> videoService.getVideo("u", videoId))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void getVideoPassesFavoriteFlagToMapper() {
        VideoEntity video = VideoEntity.builder().id(videoId).build();
        when(videoRepo.getVideoWithLikesAndComments(videoId)).thenReturn(video);
        when(favoriteVideoRepo.existsByUserIdAndVideoId("u", videoId)).thenReturn(true);

        videoService.getVideo("u", videoId);

        verify(videoMapper).toDetailResponseDTO(video, true);
    }

    @Test
    void getVideosWelcomeComputesOffsetFromPage() {
        videoService.getVideosWelcome(new VideoShortRequestDTO(3, 5, 0.5));

        verify(videoRepo).findRandomWithSeed(0.5, 5, 15);
    }

    @Test
    void markAsFavoriteIsIdempotent() {
        when(favoriteVideoRepo.findByUserIdAndVideoId("u", videoId)).thenReturn(Optional.of(new FavoriteVideo()));

        videoService.markAsFavorite("u", videoId);

        verify(favoriteVideoRepo, never()).save(any());
    }

    @Test
    void markAsFavoriteSavesNewFavorite() {
        VideoEntity videoRef = new VideoEntity();
        when(favoriteVideoRepo.findByUserIdAndVideoId("u", videoId)).thenReturn(Optional.empty());
        when(userRepo.existsById("u")).thenReturn(true);
        when(videoRepo.existsById(videoId)).thenReturn(true);
        when(userRepo.getReferenceById("u")).thenReturn(owner);
        when(videoRepo.getReferenceById(videoId)).thenReturn(videoRef);

        videoService.markAsFavorite("u", videoId);

        ArgumentCaptor<FavoriteVideo> captor = ArgumentCaptor.forClass(FavoriteVideo.class);
        verify(favoriteVideoRepo).save(captor.capture());
        assertThat(captor.getValue().getUser()).isSameAs(owner);
        assertThat(captor.getValue().getVideo()).isSameAs(videoRef);
        assertThat(captor.getValue().isFavorite()).isTrue();
    }

    @Test
    void markAsFavoriteRejectsUnknownUser() {
        when(favoriteVideoRepo.findByUserIdAndVideoId("u", videoId)).thenReturn(Optional.empty());
        when(userRepo.existsById("u")).thenReturn(false);

        assertThatThrownBy(() -> videoService.markAsFavorite("u", videoId))
                .isInstanceOf(IllegalArgumentException.class);
        verify(favoriteVideoRepo, never()).save(any());
    }

    @Test
    void markAsFavoriteRejectsUnknownVideo() {
        when(favoriteVideoRepo.findByUserIdAndVideoId("u", videoId)).thenReturn(Optional.empty());
        when(userRepo.existsById("u")).thenReturn(true);
        when(videoRepo.existsById(videoId)).thenReturn(false);

        assertThatThrownBy(() -> videoService.markAsFavorite("u", videoId))
                .isInstanceOf(IllegalArgumentException.class);
        verify(favoriteVideoRepo, never()).save(any());
    }

    @Test
    void addViewSkipsWhenCached() {
        when(videoCacheRepo.hasViewed(videoId.toString(), "u")).thenReturn(true);

        videoService.addView(new VideoRequestDTO("u", videoId.toString()));

        verifyNoInteractions(videoRepo, viewRepo);
        verify(videoCacheRepo, never()).addView(any(), any());
    }

    @Test
    void repeatViewAfterSyncIsNotCountedAgain() {
        when(videoCacheRepo.hasViewed(videoId.toString(), "u")).thenReturn(false);
        when(videoRepo.hasViewed(videoId, "u")).thenReturn(true);

        videoService.addView(new VideoRequestDTO("u", videoId.toString()));

        verify(videoCacheRepo, never()).addView(any(), any());
        verify(videoRepo, never()).incrementViews(any(), anyLong());
        verifyNoInteractions(viewRepo);
    }

    @Test
    void addViewPersistsNewView() {
        VideoEntity videoRef = new VideoEntity();
        when(userRepo.getReferenceById("u")).thenReturn(owner);
        when(videoRepo.getReferenceById(videoId)).thenReturn(videoRef);

        videoService.addView(new VideoRequestDTO("u", videoId.toString()));

        ArgumentCaptor<ViewEntity> captor = ArgumentCaptor.forClass(ViewEntity.class);
        verify(viewRepo).save(captor.capture());
        verify(videoCacheRepo).addView(videoId.toString(), "u");
        assertThat(captor.getValue().getUser()).isSameAs(owner);
        assertThat(captor.getValue().getVideo()).isSameAs(videoRef);
        assertThat(captor.getValue().getViewedAt()).isNotNull();
    }

    @Test
    void deleteVideoByOwnerDeletesAndReturnsEntity() {
        VideoEntity video = VideoEntity.builder().id(videoId).user(owner).build();
        when(videoRepo.findById(videoId)).thenReturn(Optional.of(video));

        assertThat(videoService.deleteVideo(new DeleteVideoRequestDTO(videoId, "key"), "owner")).isSameAs(video);
        verify(videoRepo).delete(video);
    }

    @Test
    void deleteVideoByStrangerIsForbidden() {
        VideoEntity video = VideoEntity.builder().id(videoId).user(owner).build();
        when(videoRepo.findById(videoId)).thenReturn(Optional.of(video));

        assertThatThrownBy(() -> videoService.deleteVideo(new DeleteVideoRequestDTO(videoId, "key"), "intruder"))
                .isInstanceOf(ForbiddenException.class);
        verify(videoRepo, never()).delete(any());
    }

    @Test
    void deleteVideoMissingThrowsNotFound() {
        assertThatThrownBy(() -> videoService.deleteVideo(new DeleteVideoRequestDTO(videoId, "key"), "owner"))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void deleteVideoFromEventDeletesWhenPresent() {
        VideoEntity video = VideoEntity.builder().id(videoId).build();
        when(videoRepo.findById(videoId)).thenReturn(Optional.of(video));

        videoService.deleteVideo(new MediaDeleteEvent(videoId, "key"));

        verify(videoRepo).delete(video);
    }

    @Test
    void deleteVideoFromEventIgnoresMissingVideo() {
        videoService.deleteVideo(new MediaDeleteEvent(videoId, "key"));

        verify(videoRepo, never()).delete(any());
    }

    @Test
    void getFavoriteVideosWrapsMappedUser() {
        when(userRepo.findWithFavoritesById("u")).thenReturn(owner);

        assertThat(videoService.getFavoriteVideos("u")).hasSize(1);
        verify(userMapper).toDtoWithFavorites(owner);
    }

    @Test
    void getUserViewsThrowsForUnknownUser() {
        when(userRepo.findByIdWithVideos("u")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> videoService.getUserViews("u")).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(userMapper);
    }

    @Test
    void getVideosWelcomeMapsRepositoryResult() {
        List<VideoEntity> videos = List.of(new VideoEntity());
        when(videoRepo.findRandomWithSeed(0.1, 6, 0)).thenReturn(videos);

        videoService.getVideosWelcome(new VideoShortRequestDTO(null, null, 0.1));

        verify(videoMapper).toShortResponseDTO(videos);
    }
}
