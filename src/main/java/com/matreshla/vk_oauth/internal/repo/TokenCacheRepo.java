package com.matreshla.vk_oauth.internal.repo;

import com.matreshla.vk_oauth.internal.repo.port.ITokenCacheRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class TokenCacheRepo implements ITokenCacheRepo {

    private final StringRedisTemplate redisTemplate;

    public void saveToken(String key, String value) {
        redisTemplate.opsForValue().set(key, value);
    }

    @Override
    public void save(String key, String value, Duration ttl) {
        redisTemplate.opsForValue().set(key, value, ttl);
    }

    @Override
    public Optional<String> getAndRemove(String key) {
        String value = redisTemplate.opsForValue().get(key);
        if (value != null) {
            redisTemplate.delete(key);
        }
        return Optional.ofNullable(value);
    }
}
