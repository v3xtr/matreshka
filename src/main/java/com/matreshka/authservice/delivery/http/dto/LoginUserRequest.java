package com.matreshka.authservice.delivery.http.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginUserRequest(
        @NotBlank(message = "Email или телефон не должен быть пустым")
        String login,

        @NotBlank(message = "Пароль не должен быть пустым")
        String password
) {}