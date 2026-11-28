package com.matreshka.authservice.application.port;

import com.matreshka.authservice.application.model.VerificationType;

/**
 * Канал доставки кода подтверждения. Реализация выбирается по {@link VerificationType}.
 */
public interface VerificationChannel {
    VerificationType type();

    void deliver(String target, String code);
}
