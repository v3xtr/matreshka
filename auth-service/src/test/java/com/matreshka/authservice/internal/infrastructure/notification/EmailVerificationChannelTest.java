package com.matreshka.authservice.internal.infrastructure.notification;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.internal.exceptions.ExternalServiceException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class EmailVerificationChannelTest {

    private static final EmailChannelProperties PROPERTIES = new EmailChannelProperties("noreply@matreshka.ru");

    @Mock
    private JavaMailSender mailSender;

    @Test
    void sendsReadableEmailWithCodeAndValidity() {
        EmailVerificationChannel channel = new EmailVerificationChannel(mailSender, PROPERTIES);

        channel.deliver("user@mail.ru", "123456");

        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(message.capture());
        assertThat(message.getValue().getFrom()).isEqualTo("noreply@matreshka.ru");
        assertThat(message.getValue().getTo()).containsExactly("user@mail.ru");
        assertThat(message.getValue().getSubject()).isEqualTo(EmailVerificationChannel.SUBJECT);
        assertThat(message.getValue().getText()).contains("123456", "действителен 5 минут");
        assertThat(channel.type()).isEqualTo(VerificationType.EMAIL);
    }

    @Test
    void mailFailureIsReportedAsExternalServiceError() {
        doThrow(new MailSendException("smtp down")).when(mailSender).send(any(SimpleMailMessage.class));

        assertThatThrownBy(() -> new EmailVerificationChannel(mailSender, PROPERTIES).deliver("user@mail.ru", "123456"))
                .isInstanceOf(ExternalServiceException.class)
                .hasMessage("Failed to send verification email")
                .hasCauseInstanceOf(MailSendException.class);
    }
}
