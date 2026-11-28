package com.matreshka.authservice.internal.infrastructure.notification;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.application.port.VerificationChannel;
import com.matreshka.authservice.internal.exceptions.ExternalServiceException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class EmailVerificationChannel implements VerificationChannel {

    private static final String MAIL_SUBJECT = "Verification Code";

    private final JavaMailSender mailSender;
    private final String fromEmail;

    public EmailVerificationChannel(
            JavaMailSender mailSender,
            @Value("${spring.mail.username}") String fromEmail
    ) {
        this.mailSender = mailSender;
        this.fromEmail = fromEmail;
    }

    @Override
    public VerificationType type() {
        return VerificationType.EMAIL;
    }

    @Override
    public void deliver(String target, String code) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromEmail);
        message.setTo(target);
        message.setSubject(MAIL_SUBJECT);
        message.setText(code);

        try {
            mailSender.send(message);
        } catch (MailException e) {
            log.error("Не удалось отправить письмо с кодом подтверждения: ", e);
            throw new ExternalServiceException("Не удалось отправить письмо", e);
        }
    }
}
