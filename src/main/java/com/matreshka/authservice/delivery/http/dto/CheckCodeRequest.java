package com.matreshka.authservice.delivery.http.dto;

import com.matreshka.authservice.application.model.VerificationType;

public record CheckCodeRequest(
        String userId,
        String code,
        VerificationType type
) { }