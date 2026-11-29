package com.matreshka.authservice.delivery.http.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record LoginUserRequest(
        @NotBlank(message = "Email или телефон не должен быть пустым")
        @Pattern(regexp = "\\s*(\\+[\\d\\s()-]{10,18}|\\d{10,15}|[^@\\s]+@[^@\\s]+\\.[^@\\s]+)\\s*", message = "Неверный формат Email или телефона")
        String login,

        @NotBlank(message = "Пароль не должен быть пустым")
        String password
) {}
