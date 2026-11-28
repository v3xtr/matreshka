package com.matreshka.authservice.internal.repo;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.internal.repo.port.AuthCacheRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.util.concurrent.TimeUnit;

@Repository
@RequiredArgsConstructor
public class RedisAuthCacheRepository implements AuthCacheRepository {

    private final StringRedisTemplate redisTemplate;

    public void saveVerificationCode(String to, String code, VerificationType type){
        redisTemplate.opsForValue().set(verificationKey(to, type), code, 5, TimeUnit.MINUTES);
    }

    public String findVerificationCode(String to, VerificationType type){
        return redisTemplate.opsForValue().get(verificationKey(to, type));
    }

    private static String verificationKey(String to, VerificationType type) {
        return type.name() + ":" + to;
    }

    public void saveRefreshToken(String userId, String refreshToken){
        String redisKey = String.format("refreshToken:%s", userId);

        if (refreshToken == null) {
            throw new RuntimeException("refreshToken must be provided");
        }
        redisTemplate.opsForValue().set(redisKey, refreshToken, 7, TimeUnit.DAYS);
    }

    public String findRefreshToken(String userId){
        String redisKey = String.format("refreshToken:%s", userId);
        return redisTemplate.opsForValue().get(redisKey);
    }
}
