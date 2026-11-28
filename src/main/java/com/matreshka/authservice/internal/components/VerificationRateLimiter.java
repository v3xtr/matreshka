package com.matreshka.authservice.internal.components;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.internal.exceptions.TooManyRequestsException;
import com.matreshka.authservice.internal.repo.port.AuthCacheRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Ограничивает количество выданных кодов (защита от спама письмами и платными SMS)
 * и количество попыток проверки кода (защита от перебора).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class VerificationRateLimiter {

    private static final Duration SEND_WINDOW = Duration.ofMinutes(10);
    private static final long MAX_SENDS_PER_WINDOW = 3;

    private static final Duration VERIFY_WINDOW = Duration.ofMinutes(5);
    private static final long MAX_VERIFY_ATTEMPTS = 5;

    private final AuthCacheRepository authCacheRepository;

    public void checkSendAllowed(String normalizedTarget, VerificationType type) {
        long sends = authCacheRepository.incrementCounter(sendKey(normalizedTarget, type), SEND_WINDOW);

        if (sends > MAX_SENDS_PER_WINDOW) {
            log.warn("Превышен лимит запросов кода подтверждения, тип: {}", type);
            throw new TooManyRequestsException("Слишком много запросов кода, попробуйте позже");
        }
    }

    public void checkVerifyAllowed(String normalizedTarget, VerificationType type) {
        long attempts = authCacheRepository.incrementCounter(verifyKey(normalizedTarget, type), VERIFY_WINDOW);

        if (attempts > MAX_VERIFY_ATTEMPTS) {
            log.warn("Превышен лимит попыток проверки кода, тип: {}", type);
            throw new TooManyRequestsException("Слишком много попыток ввода кода, попробуйте позже");
        }
    }

    public void resetVerifyAttempts(String normalizedTarget, VerificationType type) {
        authCacheRepository.deleteCounter(verifyKey(normalizedTarget, type));
    }

    private static String sendKey(String normalizedTarget, VerificationType type) {
        return "sendLimit:" + type.name() + ":" + normalizedTarget;
    }

    private static String verifyKey(String normalizedTarget, VerificationType type) {
        return "verifyLimit:" + type.name() + ":" + normalizedTarget;
    }
}
