package com.matreshka.feed_service.application.port;

import com.matreshka.feed_service.delivery.http.dto.LikeRequestDTO;

public interface ILikeService {
    void like(String userId, LikeRequestDTO likeRequestDTO);
    void unlike(String userId, LikeRequestDTO likeRequestDTO);
    long getLikesCount(String videoId);
}
