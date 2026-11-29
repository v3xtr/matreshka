package com.matreshka.authservice.internal.infrastructure.notification;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.application.port.VerificationChannel;
import com.matreshka.authservice.internal.exceptions.ExternalServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import static com.matreshka.authservice.internal.repo.port.AuthCacheRepository.VERIFICATION_CODE_TTL;

@Component
@RequiredArgsConstructor
public class EmailVerificationChannel implements VerificationChannel {

    static final String SUBJECT = "Matreshka verification code";
    private static final String BODY = """
            Your Matreshka verification code: %s

            The code is valid for %d minutes. If you did not request it, just ignore this email.
            """;

    private final JavaMailSender mailSender;
    private final EmailChannelProperties properties;

    @Override
    public VerificationType type() {
        return VerificationType.EMAIL;
    }

    @Override
    public void deliver(String target, String code) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(properties.from());
        message.setTo(target);
        message.setSubject(SUBJECT);
        message.setText(BODY.formatted(code, VERIFICATION_CODE_TTL.toMinutes()));

        try {
            mailSender.send(message);
        } catch (MailException e) {
            throw new ExternalServiceException("Failed to send verification email", e);
        }
    }
}
