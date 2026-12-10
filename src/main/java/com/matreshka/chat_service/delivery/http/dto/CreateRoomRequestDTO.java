package com.matreshka.chat_service.delivery.http.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CreateRoomRequestDTO(
        @NotBlank(message = "Укажите участника чата")
        String userA,

        @NotBlank(message = "Укажите участника чата")
        String userB,

        @NotNull(message = "Укажите объявление")
        UUID productId
) {
}
