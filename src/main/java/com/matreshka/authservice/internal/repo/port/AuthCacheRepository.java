package com.matreshka.authservice.internal.repo.port;

import com.matreshka.authservice.application.model.VerificationType;

import java.time.Duration;

public interface AuthCacheRepository {
    void saveVerificationCode(String to, String code, VerificationType type);
    String findVerificationCode(String to, VerificationType type);
    void deleteVerificationCode(String to, VerificationType type);

    long incrementCounter(String key, Duration ttl);
    void deleteCounter(String key);

    void saveRefreshToken(String userId, String refreshToken);
    String findRefreshToken(String userId);
}
