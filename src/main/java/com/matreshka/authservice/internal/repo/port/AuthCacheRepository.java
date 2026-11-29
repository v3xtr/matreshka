package com.matreshka.authservice.internal.repo.port;

import com.matreshka.authservice.application.model.VerificationType;

import java.time.Duration;

public interface AuthCacheRepository {
    Duration VERIFICATION_CODE_TTL = Duration.ofMinutes(5);

    void saveVerificationCode(String to, String code, VerificationType type);
    boolean consumeVerificationCode(String to, String code, VerificationType type);

    long incrementCounter(String key, Duration ttl);
    void deleteCounter(String key);

    void saveRefreshToken(String userId, String refreshToken);
    String findRefreshToken(String userId);
}
