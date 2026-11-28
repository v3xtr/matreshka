package com.matreshka.authservice.application.port;

import com.matreshka.authservice.application.model.VerificationType;

public interface VerificationUseCase {
    boolean verifyCode(String to, String code, VerificationType type);
}
