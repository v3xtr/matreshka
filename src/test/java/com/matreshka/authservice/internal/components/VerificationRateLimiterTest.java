package com.matreshka.authservice.internal.components;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.internal.exceptions.TooManyRequestsException;
import com.matreshka.authservice.internal.repo.port.AuthCacheRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VerificationRateLimiterTest {

    @Mock
    private AuthCacheRepository authCacheRepository;

    @InjectMocks
    private VerificationRateLimiter rateLimiter;

    @Test
    void allowsThirdSendInWindow() {
        when(authCacheRepository.incrementCounter("sendLimit:EMAIL:a@b.c", Duration.ofMinutes(10))).thenReturn(3L);

        assertThatCode(() -> rateLimiter.checkSendAllowed("a@b.c", VerificationType.EMAIL)).doesNotThrowAnyException();
    }

    @Test
    void rejectsFourthSendInWindow() {
        when(authCacheRepository.incrementCounter("sendLimit:SMS:+79991234567", Duration.ofMinutes(10))).thenReturn(4L);

        assertThatThrownBy(() -> rateLimiter.checkSendAllowed("+79991234567", VerificationType.SMS))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void allowsFifthVerifyAttemptAndRejectsSixth() {
        when(authCacheRepository.incrementCounter("verifyLimit:EMAIL:a@b.c", Duration.ofMinutes(5))).thenReturn(5L, 6L);

        assertThatCode(() -> rateLimiter.checkVerifyAllowed("a@b.c", VerificationType.EMAIL)).doesNotThrowAnyException();
        assertThatThrownBy(() -> rateLimiter.checkVerifyAllowed("a@b.c", VerificationType.EMAIL))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void resetDeletesVerifyCounter() {
        rateLimiter.resetVerifyAttempts("a@b.c", VerificationType.EMAIL);

        verify(authCacheRepository).deleteCounter("verifyLimit:EMAIL:a@b.c");
    }
}
