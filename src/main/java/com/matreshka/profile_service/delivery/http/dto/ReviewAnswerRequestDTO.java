package com.matreshka.profile_service.delivery.http.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record ReviewAnswerRequestDTO(
        @NotBlank(message = "Ответ не может быть пустым")
        @Size(max = 2000, message = "Ответ не может быть длиннее 2000 символов")
        String replyText,
        UUID productId
) {
}
