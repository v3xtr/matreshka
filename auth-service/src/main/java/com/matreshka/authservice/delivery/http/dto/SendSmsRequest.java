package com.matreshka.authservice.delivery.http.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record SendSmsRequest(
        @NotBlank(message = "Телефон не должен быть пустым")
        @Pattern(regexp = "\\+?[\\d\\s()-]{10,18}", message = "Неверный формат телефона")
        String phone
) {
}
