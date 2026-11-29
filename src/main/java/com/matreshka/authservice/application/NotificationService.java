package com.matreshka.authservice.application;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.application.port.NotificationUseCase;
import com.matreshka.authservice.application.port.VerificationChannel;
import com.matreshka.authservice.internal.components.VerificationCodeGenerator;
import com.matreshka.authservice.internal.components.VerificationRateLimiter;
import com.matreshka.authservice.internal.components.VerificationTargetLocator;
import com.matreshka.authservice.internal.exceptions.BadRequestException;
import com.matreshka.authservice.internal.repo.port.AuthCacheRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
public class NotificationService implements NotificationUseCase {

    private final AuthCacheRepository authCacheRepository;
    private final VerificationCodeGenerator codeGenerator;
    private final VerificationRateLimiter rateLimiter;
    private final VerificationTargetLocator targetLocator;
    private final Map<VerificationType, VerificationChannel> channels;

    public NotificationService(
            AuthCacheRepository authCacheRepository,
            VerificationCodeGenerator codeGenerator,
            VerificationRateLimiter rateLimiter,
            VerificationTargetLocator targetLocator,
            List<VerificationChannel> channels
    ){
        this.authCacheRepository = authCacheRepository;
        this.codeGenerator = codeGenerator;
        this.rateLimiter = rateLimiter;
        this.targetLocator = targetLocator;
        this.channels = channels.stream().collect(Collectors.toMap(VerificationChannel::type, Function.identity()));
    }

    @Override
    public void sendMail(String to) {
        sendCode(to, VerificationType.EMAIL);
    }

    @Override
    public void sendSms(String to) {
        sendCode(to, VerificationType.SMS);
    }

    private void sendCode(String to, VerificationType type) {
        String target = type.normalize(to);

        rateLimiter.checkSendAllowed(target, type);

        if (targetLocator.find(target, type).isEmpty()) {
            log.warn("[AUTH-SERVICE] Запрошен код подтверждения для неизвестного адресата, тип: {}", type);
            return;
        }

        VerificationChannel channel = channel(type);
        String code = codeGenerator.generateCode();

        authCacheRepository.saveVerificationCode(target, code, type);
        channel.deliver(target, code);

        log.info("[AUTH-SERVICE] Код подтверждения отправлен, тип: {}", type);
    }

    private VerificationChannel channel(VerificationType type) {
        VerificationChannel channel = channels.get(type);

        if (channel == null) {
            throw new BadRequestException("Неподдерживаемый тип подтверждения: " + type);
        }

        return channel;
    }
}
