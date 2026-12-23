package com.matreshka.authservice.application;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.application.port.VerificationUseCase;
import com.matreshka.authservice.internal.components.VerificationRateLimiter;
import com.matreshka.authservice.internal.components.VerificationTargetLocator;
import com.matreshka.authservice.internal.repo.UserRepository;
import com.matreshka.authservice.internal.repo.port.AuthCacheRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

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

        log.info("[AUTH-SERVICE] Checking verification code, type: {}", type);

        rateLimiter.checkVerifyAllowed(target, type);

        if (!authCacheRepository.consumeVerificationCode(target, code, type)) {
            return false;
        }

        markVerified(target, type);
        rateLimiter.resetVerifyAttempts(target, type);

        return true;
    }

    private void markVerified(String target, VerificationType type) {
        String userId = targetLocator.locate(target, type).getId();

        switch (type) {
            case EMAIL -> userRepository.markEmailVerified(userId);
            case SMS -> userRepository.markPhoneVerified(userId);
        }
    }
}
