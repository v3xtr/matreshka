package com.matreshka.chat_service.internal.repo;

import com.matreshka.chat_service.internal.repo.port.IRoomPresenceRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;

@Repository
@RequiredArgsConstructor
public class RedisRoomPresenceRepo implements IRoomPresenceRepo {

    private static final String KEY_PREFIX = "chat:presence:";

    private final StringRedisTemplate redisTemplate;

    @Override
    public void add(String roomId, String userId, String subscription, Instant expiresAt) {
        String key = key(roomId, userId);
        redisTemplate.opsForZSet().add(key, subscription, expiresAt.toEpochMilli());
        redisTemplate.expireAt(key, expiresAt);
    }

    @Override
    public void remove(String roomId, String userId, String subscription) {
        redisTemplate.opsForZSet().remove(key(roomId, userId), subscription);
    }

    @Override
    public boolean isPresent(String roomId, String userId, Instant now) {
        Long alive = redisTemplate.opsForZSet().count(key(roomId, userId), now.toEpochMilli(), Double.POSITIVE_INFINITY);
        return alive != null && alive > 0;
    }

    private static String key(String roomId, String userId) {
        return KEY_PREFIX + roomId + ":" + userId;
    }
}
