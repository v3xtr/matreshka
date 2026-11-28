package com.matreshka.authservice.internal.components;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

@Component
public class VerificationCodeGenerator {

    private static final String CODE_FORMAT = "%06d";
    private static final int CODE_BOUND = 1_000_000;

    private final SecureRandom random = new SecureRandom();

    public String generateCode() {
        return String.format(CODE_FORMAT, random.nextInt(CODE_BOUND));
    }
}
