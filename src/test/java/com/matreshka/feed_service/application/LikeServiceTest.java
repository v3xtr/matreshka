package com.matreshka.feed_service.application;

import com.matreshka.feed_service.delivery.http.dto.LikeRequestDTO;
import com.matreshka.feed_service.internal.NotFoundException;
import com.matreshka.feed_service.internal.repo.ILikeRepo;
import com.matreshka.feed_service.internal.repo.IUserRepo;
import com.matreshka.feed_service.internal.repo.IVideoRepo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LikeServiceTest {

    @Mock ILikeRepo likeRepo;
    @Mock IVideoRepo videoRepo;
    @Mock IUserRepo userRepo;
    @InjectMocks LikeService likeService;

    private final UUID videoId = UUID.randomUUID();

    @Test
    void firstLikeByUserIncrementsCounter() {
        when(userRepo.existsById("u")).thenReturn(true);
        when(videoRepo.existsById(videoId)).thenReturn(true);
        when(likeRepo.insertIfAbsent(any(), eq("u"), eq(videoId))).thenReturn(1);

        likeService.like("u", new LikeRequestDTO(videoId.toString()));

        verify(videoRepo).incrementLikes(videoId, 1L);
    }

    @Test
    void repeatedLikeBySameUserIsIgnored() {
        when(userRepo.existsById("u")).thenReturn(true);
        when(videoRepo.existsById(videoId)).thenReturn(true);
        when(likeRepo.insertIfAbsent(any(), eq("u"), eq(videoId))).thenReturn(0);

        likeService.like("u", new LikeRequestDTO(videoId.toString()));

        verify(videoRepo, never()).incrementLikes(any(), anyLong());
    }

    @Test
    void likeOfMissingVideoIsRejected() {
        when(userRepo.existsById("u")).thenReturn(true);
        when(videoRepo.existsById(videoId)).thenReturn(false);

        assertThatThrownBy(() -> likeService.like("u", new LikeRequestDTO(videoId.toString())))
                .isInstanceOf(NotFoundException.class);
        verifyNoInteractions(likeRepo);
    }

    @Test
    void likeByUnknownUserIsRejected() {
        when(userRepo.existsById("u")).thenReturn(false);

        assertThatThrownBy(() -> likeService.like("u", new LikeRequestDTO(videoId.toString())))
                .isInstanceOf(NotFoundException.class);
        verifyNoInteractions(likeRepo);
    }

    @Test
    void unlikeRemovesOnlyTheUsersLikeAndDecrementsCounter() {
        when(likeRepo.deleteByUserIdAndVideoId("u", videoId)).thenReturn(1);

        likeService.unlike("u", new LikeRequestDTO(videoId.toString()));

        verify(likeRepo).deleteByUserIdAndVideoId("u", videoId);
        verify(videoRepo).incrementLikes(videoId, -1L);
    }

    @Test
    void unlikeWithoutExistingLikeLeavesCounterUntouched() {
        when(likeRepo.deleteByUserIdAndVideoId("u", videoId)).thenReturn(0);

        likeService.unlike("u", new LikeRequestDTO(videoId.toString()));

        verify(videoRepo, never()).incrementLikes(any(), anyLong());
    }

    @Test
    void likesCountReadsPersistedCounter() {
        when(videoRepo.getLikes(videoId)).thenReturn(7L);

        assertThat(likeService.getLikesCount(videoId.toString())).isEqualTo(7L);
    }
}
