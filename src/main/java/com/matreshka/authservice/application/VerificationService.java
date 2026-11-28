package com.matreshka.authservice.application;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.application.port.VerificationUseCase;
import com.matreshka.authservice.internal.components.VerificationRateLimiter;
import com.matreshka.authservice.internal.components.VerificationTargetLocator;
import com.matreshka.authservice.internal.infrastructure.persistence.UserEntity;
import com.matreshka.authservice.internal.repo.UserRepository;
import com.matreshka.authservice.internal.repo.port.AuthCacheRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Service
@RequiredArgsConstructor
@Slf4j
public class VerificationService implements VerificationUseCase {

    private final AuthCacheRepository authCacheRepository;
    private final UserRepository userRepository;
    private final VerificationRateLimiter rateLimiter;
    private final VerificationTargetLocator targetLocator;

    @Override
    @Transactional
    public boolean verifyCode(String to, String code, VerificationType type){
        String target = type.normalize(to);

        log.info("[AUTH-SERVICE] Проверка кода подтверждения, тип: {}", type);

        rateLimiter.checkVerifyAllowed(target, type);

        String cacheCode = authCacheRepository.findVerificationCode(target, type);

        if (!matches(code, cacheCode)) {
            return false;
        }

        markVerified(target, type);

        authCacheRepository.deleteVerificationCode(target, type);
        rateLimiter.resetVerifyAttempts(target, type);

        return true;
    }

    private void markVerified(String target, VerificationType type) {
        UserEntity user = targetLocator.locate(target, type);

        switch (type) {
            case EMAIL -> user.setEmailVerified(true);
            case SMS -> user.setPhoneVerified(true);
        }

        user.setVerified(user.isEmailVerified() && user.isPhoneVerified());

        userRepository.save(user);
    }

    private static boolean matches(String code, String cacheCode) {
        if (code == null || cacheCode == null) {
            return false;
        }

        return MessageDigest.isEqual(
                code.getBytes(StandardCharsets.UTF_8),
                cacheCode.getBytes(StandardCharsets.UTF_8)
        );
    }
}
