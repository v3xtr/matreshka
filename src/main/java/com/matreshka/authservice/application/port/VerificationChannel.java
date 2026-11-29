package com.matreshka.authservice.application.port;

import com.matreshka.authservice.application.model.VerificationType;

public interface VerificationChannel {
    VerificationType type();

    void deliver(String target, String code);
}
