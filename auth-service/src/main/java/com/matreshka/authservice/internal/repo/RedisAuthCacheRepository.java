package com.matreshka.authservice.internal.repo;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.internal.repo.port.AuthCacheRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class RedisAuthCacheRepository implements AuthCacheRepository {

    private static final Duration REFRESH_TOKEN_TTL = Duration.ofDays(7);

    static final RedisScript<Long> INCREMENT_COUNTER_SCRIPT = RedisScript.of("""
            local counter = redis.call('INCR', KEYS[1])
            if counter == 1 then
                redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return counter
            """, Long.class);

    static final RedisScript<Long> CONSUME_CODE_SCRIPT = RedisScript.of("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redisTemplate;

    @Override
    public void saveVerificationCode(String to, String code, VerificationType type){
        redisTemplate.opsForValue().set(verificationKey(to, type), code, VERIFICATION_CODE_TTL);
    }

    @Override
    public boolean consumeVerificationCode(String to, String code, VerificationType type){
        Long deleted = redisTemplate.execute(CONSUME_CODE_SCRIPT, List.of(verificationKey(to, type)), code);
        return Long.valueOf(1).equals(deleted);
    }

    @Override
    public long incrementCounter(String key, Duration ttl){
        return redisTemplate.execute(INCREMENT_COUNTER_SCRIPT, List.of(key), String.valueOf(ttl.toMillis()));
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
