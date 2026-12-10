package com.matreshka.feed_service.application;

import com.matreshka.feed_service.application.port.ILikeService;
import com.matreshka.feed_service.delivery.http.dto.LikeRequestDTO;
import com.matreshka.feed_service.internal.NotFoundException;
import com.matreshka.feed_service.internal.repo.ILikeRepo;
import com.matreshka.feed_service.internal.repo.IUserRepo;
import com.matreshka.feed_service.internal.repo.IVideoRepo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class LikeService implements ILikeService {

    private final ILikeRepo likeRepo;
    private final IVideoRepo videoRepo;
    private final IUserRepo userRepo;

    @Override
    @Transactional
    public void like(String userId, LikeRequestDTO likeRequestDTO) {
        UUID videoId = UUID.fromString(likeRequestDTO.videoId());
        if (!userRepo.existsById(userId)) {
            throw new NotFoundException("Пользователь не найден");
        }
        if (!videoRepo.existsById(videoId)) {
            throw new NotFoundException("Видео не найдено");
        }

        if (likeRepo.insertIfAbsent(UUID.randomUUID(), userId, videoId) > 0) {
            videoRepo.incrementLikes(videoId, 1L);
            log.info("User {} liked video {}", userId, videoId);
        }
    }

    @Override
    @Transactional
    public void unlike(String userId, LikeRequestDTO likeRequestDTO) {
        UUID videoId = UUID.fromString(likeRequestDTO.videoId());

        if (likeRepo.deleteByUserIdAndVideoId(userId, videoId) > 0) {
            videoRepo.incrementLikes(videoId, -1L);
            log.info("User {} removed like from video {}", userId, videoId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public long getLikesCount(String videoId) {
        return videoRepo.getLikes(UUID.fromString(videoId));
    }
}
