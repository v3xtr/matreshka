package com.matreshka.authservice.internal.repo.port;

import com.matreshka.authservice.application.model.VerificationType;

public interface AuthCacheRepository {
    void saveVerificationCode(String to, String code, VerificationType type);
    String findVerificationCode(String to, VerificationType type);
    void saveRefreshToken(String userId, String refreshToken);
}
