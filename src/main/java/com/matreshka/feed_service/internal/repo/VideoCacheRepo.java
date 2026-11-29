package com.matreshka.feed_service.internal.repo;

import com.matreshka.feed_service.internal.repo.port.IVideoCacheRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class VideoCacheRepo implements IVideoCacheRepo {

    private final StringRedisTemplate redisTemplate;

    public void addView(String videoId, String userId){
        redisTemplate.opsForValue().increment(viewKey(videoId, userId));
    }

    @Override
    public boolean hasViewed(String videoId, String userId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(viewKey(videoId, userId)));
    }

    private static String viewKey(String videoId, String userId) {
        return "views:post:" + videoId + ":userId" + userId;
    }
}