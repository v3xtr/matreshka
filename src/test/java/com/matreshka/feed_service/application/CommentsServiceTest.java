package com.matreshka.feed_service.application;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.matreshka.feed_service.internal.NotFoundException;
import com.matreshka.feed_service.delivery.http.dto.CommentRequestDTO;
import com.matreshka.feed_service.internal.infrastructure.mapper.ICommentMapper;
import com.matreshka.feed_service.internal.infrastructure.persistence.CommentEntity;
import com.matreshka.feed_service.internal.infrastructure.persistence.UserEntity;
import com.matreshka.feed_service.internal.infrastructure.persistence.VideoEntity;
import com.matreshka.feed_service.internal.repo.ICommentRepo;
import com.matreshka.feed_service.internal.repo.IUserRepo;
import com.matreshka.feed_service.internal.repo.IVideoRepo;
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
class CommentsServiceTest {

    @Mock ICommentRepo commentRepo;
    @Mock IUserRepo userRepo;
    @Mock IVideoRepo videoRepo;
    @Mock ICommentMapper commentMapper;
    @InjectMocks CommentsService commentsService;

    @Test
    void addCommentLinksAuthorAndVideoAndStampsCreation() {
        UUID videoId = UUID.randomUUID();
        CommentRequestDTO request = new CommentRequestDTO(videoId, "hi", null);
        CommentEntity comment = new CommentEntity();
        UserEntity user = new UserEntity();
        VideoEntity video = new VideoEntity();
        when(videoRepo.existsById(videoId)).thenReturn(true);
        when(commentMapper.toEntity(request)).thenReturn(comment);
        when(userRepo.getReferenceById("u")).thenReturn(user);
        when(videoRepo.getReferenceById(videoId)).thenReturn(video);

        commentsService.addComment(request, "u");

        verify(commentRepo).save(comment);
        assertThat(comment.getUser()).isSameAs(user);
        assertThat(comment.getVideo()).isSameAs(video);
        assertThat(comment.getCreatedAt()).isNotNull();
    }

    @Test
    void commentOnMissingVideoIsNotFound() {
        UUID videoId = UUID.randomUUID();
        when(videoRepo.existsById(videoId)).thenReturn(false);

        assertThatThrownBy(() -> commentsService.addComment(new CommentRequestDTO(videoId, "hi", null), "u"))
                .isInstanceOf(NotFoundException.class);
        verifyNoInteractions(commentRepo);
    }
}
