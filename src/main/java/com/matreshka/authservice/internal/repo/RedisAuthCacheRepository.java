package com.matreshka.authservice.internal.repo;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.internal.repo.port.AuthCacheRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;

@Repository
@RequiredArgsConstructor
public class RedisAuthCacheRepository implements AuthCacheRepository {

    private static final Duration VERIFICATION_CODE_TTL = Duration.ofMinutes(5);
    private static final Duration REFRESH_TOKEN_TTL = Duration.ofDays(7);

    private final StringRedisTemplate redisTemplate;

    @Override
    public void saveVerificationCode(String to, String code, VerificationType type){
        redisTemplate.opsForValue().set(verificationKey(to, type), code, VERIFICATION_CODE_TTL);
    }

    @Override
    public String findVerificationCode(String to, VerificationType type){
        return redisTemplate.opsForValue().get(verificationKey(to, type));
    }

    @Override
    public void deleteVerificationCode(String to, VerificationType type){
        redisTemplate.delete(verificationKey(to, type));
    }

    @Override
    public long incrementCounter(String key, Duration ttl){
        Long counter = redisTemplate.opsForValue().increment(key);

        if (counter == null) {
            return 1;
        }

        if (counter == 1) {
            redisTemplate.expire(key, ttl);
        }

        return counter;
    }

    @Override
    public void deleteCounter(String key){
        redisTemplate.delete(key);
    }

    private static String verificationKey(String to, VerificationType type) {
        return type.name() + ":" + to;
    }

    @Override
    public void saveRefreshToken(String userId, String refreshToken){
        if (refreshToken == null) {
            throw new RuntimeException("refreshToken must be provided");
        }

        redisTemplate.opsForValue().set(refreshTokenKey(userId), refreshToken, REFRESH_TOKEN_TTL);
    }

    @Override
    public String findRefreshToken(String userId){
        return redisTemplate.opsForValue().get(refreshTokenKey(userId));
    }

    private static String refreshTokenKey(String userId) {
        return String.format("refreshToken:%s", userId);
    }
}
