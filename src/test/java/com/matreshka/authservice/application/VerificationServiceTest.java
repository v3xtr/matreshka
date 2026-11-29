package com.matreshka.authservice.application;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.internal.components.VerificationRateLimiter;
import com.matreshka.authservice.internal.components.VerificationTargetLocator;
import com.matreshka.authservice.internal.exceptions.TooManyRequestsException;
import com.matreshka.authservice.internal.infrastructure.persistence.UserEntity;
import com.matreshka.authservice.internal.repo.UserRepository;
import com.matreshka.authservice.internal.repo.port.AuthCacheRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VerificationServiceTest {

    @Mock
    private AuthCacheRepository authCacheRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private VerificationRateLimiter rateLimiter;

    @Mock
    private VerificationTargetLocator targetLocator;

    @InjectMocks
    private VerificationService verificationService;

    @Test
    void validEmailCodeMarksEmailVerifiedAndResetsAttempts() {
        UserEntity user = UserEntity.builder().id("1").phoneVerified(false).build();
        when(authCacheRepository.consumeVerificationCode("a@b.c", "123456", VerificationType.EMAIL)).thenReturn(true);
        when(targetLocator.locate("a@b.c", VerificationType.EMAIL)).thenReturn(user);

        assertThat(verificationService.verifyCode(" A@B.c ", "123456", VerificationType.EMAIL)).isTrue();

        assertThat(user.isEmailVerified()).isTrue();
        assertThat(user.isVerified()).isFalse();
        verify(rateLimiter).checkVerifyAllowed("a@b.c", VerificationType.EMAIL);
        verify(userRepository).save(user);
        verify(rateLimiter).resetVerifyAttempts("a@b.c", VerificationType.EMAIL);
    }

    @Test
    void validSmsCodeOnEmailVerifiedUserMarksUserFullyVerified() {
        UserEntity user = UserEntity.builder().id("1").emailVerified(true).build();
        when(authCacheRepository.consumeVerificationCode("+79991234567", "123456", VerificationType.SMS)).thenReturn(true);
        when(targetLocator.locate("+79991234567", VerificationType.SMS)).thenReturn(user);

        assertThat(verificationService.verifyCode("8 (999) 123-45-67", "123456", VerificationType.SMS)).isTrue();

        assertThat(user.isPhoneVerified()).isTrue();
        assertThat(user.isVerified()).isTrue();
    }

    @Test
    void wrongCodeReturnsFalseWithoutTouchingUser() {
        when(authCacheRepository.consumeVerificationCode("a@b.c", "000000", VerificationType.EMAIL)).thenReturn(false);

        assertThat(verificationService.verifyCode("a@b.c", "000000", VerificationType.EMAIL)).isFalse();

        verifyNoInteractions(targetLocator, userRepository);
        verify(rateLimiter, never()).resetVerifyAttempts(anyString(), any());
    }

    @Test
    void exceededAttemptsStopsBeforeConsumingCode() {
        doThrow(new TooManyRequestsException("limit")).when(rateLimiter).checkVerifyAllowed("a@b.c", VerificationType.EMAIL);

        assertThatThrownBy(() -> verificationService.verifyCode("a@b.c", "123456", VerificationType.EMAIL))
                .isInstanceOf(TooManyRequestsException.class);

        verifyNoInteractions(authCacheRepository, userRepository);
    }
}
