package com.matreshka.authservice.application;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.application.port.VerificationChannel;
import com.matreshka.authservice.internal.components.VerificationCodeGenerator;
import com.matreshka.authservice.internal.components.VerificationRateLimiter;
import com.matreshka.authservice.internal.components.VerificationTargetLocator;
import com.matreshka.authservice.internal.exceptions.BadRequestException;
import com.matreshka.authservice.internal.exceptions.ExternalServiceException;
import com.matreshka.authservice.internal.exceptions.TooManyRequestsException;
import com.matreshka.authservice.internal.infrastructure.persistence.UserEntity;
import com.matreshka.authservice.internal.repo.port.AuthCacheRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private AuthCacheRepository authCacheRepository;

    @Mock
    private VerificationCodeGenerator codeGenerator;

    @Mock
    private VerificationRateLimiter rateLimiter;

    @Mock
    private VerificationTargetLocator targetLocator;

    @Mock
    private VerificationChannel emailChannel;

    private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        when(emailChannel.type()).thenReturn(VerificationType.EMAIL);
        notificationService = new NotificationService(authCacheRepository, codeGenerator, rateLimiter, targetLocator, List.of(emailChannel));
    }

    @Test
    void sendMailStoresCodeBeforeDelivering() {
        when(targetLocator.find("a@b.c", VerificationType.EMAIL)).thenReturn(Optional.of(new UserEntity()));
        when(codeGenerator.generateCode()).thenReturn("123456");

        notificationService.sendMail(" A@b.C ");

        InOrder order = inOrder(rateLimiter, authCacheRepository, emailChannel);
        order.verify(rateLimiter).checkSendAllowed("a@b.c", VerificationType.EMAIL);
        order.verify(authCacheRepository).saveVerificationCode("a@b.c", "123456", VerificationType.EMAIL);
        order.verify(emailChannel).deliver("a@b.c", "123456");
    }

    @Test
    void deliveryFailureIsPropagated() {
        when(targetLocator.find("a@b.c", VerificationType.EMAIL)).thenReturn(Optional.of(new UserEntity()));
        when(codeGenerator.generateCode()).thenReturn("123456");
        doThrow(new ExternalServiceException("Failed to send verification email")).when(emailChannel).deliver("a@b.c", "123456");

        assertThatThrownBy(() -> notificationService.sendMail("a@b.c")).isInstanceOf(ExternalServiceException.class);
    }

    @Test
    void sendSmsUsesSmsChannelWithNormalizedPhone() {
        VerificationChannel smsChannel = mock(VerificationChannel.class);
        when(smsChannel.type()).thenReturn(VerificationType.SMS);
        NotificationService service = new NotificationService(authCacheRepository, codeGenerator, rateLimiter, targetLocator, List.of(emailChannel, smsChannel));
        when(targetLocator.find("+79991234567", VerificationType.SMS)).thenReturn(Optional.of(new UserEntity()));
        when(codeGenerator.generateCode()).thenReturn("654321");

        service.sendSms("8 (999) 123-45-67");

        verify(authCacheRepository).saveVerificationCode("+79991234567", "654321", VerificationType.SMS);
        verify(smsChannel).deliver("+79991234567", "654321");
    }

    @Test
    void rateLimitedRequestNeverLooksUpOrSends() {
        doThrow(new TooManyRequestsException("limit")).when(rateLimiter).checkSendAllowed("a@b.c", VerificationType.EMAIL);

        assertThatThrownBy(() -> notificationService.sendMail("a@b.c")).isInstanceOf(TooManyRequestsException.class);

        verifyNoInteractions(targetLocator, codeGenerator, authCacheRepository);
    }

    @Test
    void unknownTargetIsSilentlyIgnored() {
        when(targetLocator.find("a@b.c", VerificationType.EMAIL)).thenReturn(Optional.empty());

        notificationService.sendMail("a@b.c");

        verify(rateLimiter).checkSendAllowed("a@b.c", VerificationType.EMAIL);
        verifyNoInteractions(codeGenerator, authCacheRepository);
    }

    @Test
    void unsupportedChannelFailsWithoutStoringCode() {
        when(targetLocator.find("+79991234567", VerificationType.SMS)).thenReturn(Optional.of(new UserEntity()));

        assertThatThrownBy(() -> notificationService.sendSms("89991234567")).isInstanceOf(BadRequestException.class);

        verifyNoInteractions(codeGenerator, authCacheRepository);
    }
}
