package com.matreshka.authservice.delivery.http.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.matreshka.authservice.application.model.VerificationType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record CheckCodeRequest(
        @NotBlank(message = "Email или телефон не должен быть пустым")
        @JsonAlias({"userId", "to", "target"})
        String target,

        @NotBlank(message = "Код не должен быть пустым")
        @Pattern(regexp = "\\d{6}", message = "Код должен состоять из 6 цифр")
        String code,

        @NotNull(message = "Тип подтверждения не должен быть пустым")
        VerificationType type
) { }
