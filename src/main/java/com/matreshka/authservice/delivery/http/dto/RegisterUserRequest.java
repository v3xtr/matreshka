package com.matreshka.authservice.delivery.http.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterUserRequest(
        @NotBlank(message = "Email не должен быть пустым")
        @Email(message = "Неверный формат Email")
        String email,

        @NotBlank(message = "Телефон не должен быть пустым")
        @Pattern(regexp = "\\+?[\\d\\s()-]{10,18}", message = "Неверный формат телефона")
        String phone,

        @NotBlank(message = "Имя не должно быть пустым")
        String name,

        @NotBlank(message = "Пароль не должен быть пустым")
        @Size(min = 8, max = 72, message = "Пароль должен быть от 8 до 72 символов")
        String password
) {}
