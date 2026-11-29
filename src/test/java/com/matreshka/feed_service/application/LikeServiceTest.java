package com.matreshka.feed_service.application;

import com.matreshka.feed_service.delivery.http.dto.LikeRequestDTO;
import com.matreshka.feed_service.internal.repo.IVideoRepo;
import com.matreshka.feed_service.internal.repo.port.IVideoCacheRepo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LikeServiceTest {

    @Mock IVideoCacheRepo videoCacheRepo;
    @Mock IVideoRepo videoRepo;
    @InjectMocks LikeService likeService;

    @Test
    void likeAndUnlikeGoThroughCache() {
        likeService.like(new LikeRequestDTO("v"));
        likeService.unlike(new LikeRequestDTO("v"));

        verify(videoCacheRepo).like("v");
        verify(videoCacheRepo).unlike("v");
    }

    @Test
    void likesCountAddsCacheDeltaToPersistedLikes() {
        UUID id = UUID.randomUUID();
        when(videoRepo.getLikes(id)).thenReturn(10L);
        when(videoCacheRepo.getDelta(id.toString())).thenReturn(-3L);

        assertThat(likeService.getLikesCount(id.toString())).isEqualTo(7L);
    }
}
