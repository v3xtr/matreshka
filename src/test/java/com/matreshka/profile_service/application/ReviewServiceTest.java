package com.matreshka.profile_service.application;

import com.matreshka.profile_service.delivery.http.dto.ReviewRequestDTO;
import com.matreshka.profile_service.internal.infrastructure.exceptions.ConflictException;
import com.matreshka.profile_service.internal.infrastructure.exceptions.ForbiddenException;
import com.matreshka.profile_service.internal.infrastructure.exceptions.NotFoundException;
import com.matreshka.profile_service.internal.infrastructure.mapper.IReviewMapper;
import com.matreshka.profile_service.internal.infrastructure.persistence.ReviewEntity;
import com.matreshka.profile_service.internal.infrastructure.persistence.UserEntity;
import com.matreshka.profile_service.internal.repo.IReviewRepo;
import com.matreshka.profile_service.internal.repo.IUserRepo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    @Mock
    private IUserRepo userRepo;
    @Mock
    private IReviewRepo reviewRepo;
    @Mock
    private IReviewMapper reviewMapper;

    @InjectMocks
    private ReviewService reviewService;

    private final UUID reviewId = UUID.randomUUID();

    @Test
    void createReviewSavesReviewAndRecalculatesRating() {
        UserEntity target = UserEntity.builder().id("u1").rating(4.0).ratingsCount(2).build();
        ReviewRequestDTO dto = new ReviewRequestDTO("u1", "a1", 5, "great");
        ReviewEntity review = new ReviewEntity();
        when(userRepo.findById("u1")).thenReturn(Optional.of(target));
        when(reviewMapper.toEntity(dto, target)).thenReturn(review);

        reviewService.createReview(dto);

        verify(reviewRepo).save(review);
        verify(userRepo).save(target);
        assertThat(target.getRating()).isEqualTo(4.3);
        assertThat(target.getRatingsCount()).isEqualTo(3);
    }

    @Test
    void createReviewFirstRatingReplacesDefault() {
        UserEntity target = UserEntity.builder().id("u1").rating(null).ratingsCount(null).build();
        ReviewRequestDTO dto = new ReviewRequestDTO("u1", "a1", 2, "meh");
        when(userRepo.findById("u1")).thenReturn(Optional.of(target));

        reviewService.createReview(dto);

        assertThat(target.getRating()).isEqualTo(2.0);
        assertThat(target.getRatingsCount()).isEqualTo(1);
    }

    @Test
    void createReviewThrowsWhenTargetMissing() {
        when(userRepo.findById("u1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> reviewService.createReview(new ReviewRequestDTO("u1", "a1", 5, "x")))
                .isInstanceOf(NotFoundException.class);
        verify(reviewRepo, never()).save(any());
    }

    @Test
    void replyToReviewStoresReplyForOwner() {
        ReviewEntity review = reviewFor("u1", false);
        when(reviewRepo.findById(reviewId)).thenReturn(Optional.of(review));

        reviewService.replyToReview(reviewId, "u1", "thanks");

        assertThat(review.getOwnerReply()).isEqualTo("thanks");
        assertThat(review.getIsReplied()).isTrue();
        verify(reviewRepo).save(review);
    }

    @Test
    void replyToReviewRejectsNonOwner() {
        when(reviewRepo.findById(reviewId)).thenReturn(Optional.of(reviewFor("u1", false)));

        assertThatThrownBy(() -> reviewService.replyToReview(reviewId, "u2", "x"))
                .isInstanceOf(ForbiddenException.class);
        verify(reviewRepo, never()).save(any());
    }

    @Test
    void replyToReviewRejectsSecondReply() {
        when(reviewRepo.findById(reviewId)).thenReturn(Optional.of(reviewFor("u1", true)));

        assertThatThrownBy(() -> reviewService.replyToReview(reviewId, "u1", "x"))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void replyToReviewThrowsWhenMissing() {
        when(reviewRepo.findById(reviewId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> reviewService.replyToReview(reviewId, "u1", "x"))
                .isInstanceOf(NotFoundException.class);
    }

    private static ReviewEntity reviewFor(String ownerId, boolean replied) {
        return ReviewEntity.builder()
                .targetUser(UserEntity.builder().id(ownerId).build())
                .isReplied(replied)
                .build();
    }

    @Test
    void createReviewRejectsReviewingYourself() {
        assertThatThrownBy(() -> reviewService.createReview(new ReviewRequestDTO("u1", "u1", 5, "me")))
                .isInstanceOf(ForbiddenException.class);
        verify(reviewRepo, never()).save(any());
    }
}
