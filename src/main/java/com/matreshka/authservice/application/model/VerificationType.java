package com.matreshka.authservice.application.model;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum VerificationType {
    EMAIL,
    SMS;

    @JsonCreator
    public static VerificationType fromString(String value) {
        return VerificationType.valueOf(value.trim().toUpperCase());
    }
}
