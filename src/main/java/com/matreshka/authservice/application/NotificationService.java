package com.matreshka.authservice.application;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.application.port.NotificationUseCase;
import com.matreshka.authservice.internal.repo.RedisAuthCacheRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Random;

@Service
@Slf4j
public class NotificationService implements NotificationUseCase {

    private static final String SMS_SEND_URL = "https://sms.ru/sms/send";

    private final JavaMailSender mailSender;
    private final RedisAuthCacheRepository authCacheRepository;
    private final RestClient restClient = RestClient.create();

    private final String fromEmail;
    private final String smsApiId;

    public NotificationService(
            @Value("${spring.mail.username}") String fromEmail,
            @Value("${sms.ru.api-id}") String smsApiId,
            JavaMailSender mailSender,
            RedisAuthCacheRepository authCacheRepository
    ){
        this.fromEmail = fromEmail;
        this.smsApiId = smsApiId;
        this.mailSender = mailSender;
        this.authCacheRepository = authCacheRepository;
    }

    @Override
    public void sendMail(String to) {
        String code = String.format("%06d", new Random().nextInt(999999));
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromEmail);
        message.setTo(to);
        message.setSubject("Verification Code");
        message.setText(code);

        authCacheRepository.saveVerificationCode(to, code, VerificationType.EMAIL);

        mailSender.send(message);
    }

    @Override
    public void sendSms(String to) {
        String code = String.format("%06d", new Random().nextInt(999999));

        JsonNode response = restClient.get()
                .uri(SMS_SEND_URL
                        + "?api_id=" + smsApiId
                        + "&to=" + encode(to)
                        + "&msg=" + encode(code)
                        + "&json=1")
                .retrieve()
                .body(JsonNode.class);

        if (response == null || !"OK".equals(response.path("status").asString())) {
            log.error("Не удалось отправить SMS на {}: {}", to, response);
            throw new RuntimeException("Не удалось отправить SMS: " + response);
        }

        authCacheRepository.saveVerificationCode(to, code, VerificationType.SMS);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
