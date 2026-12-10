package com.matreshka.products_service.delivery.http.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record UpdateVideoInAdvertRequestDTO(
        @NotNull(message = "Укажите id объявления")
        UUID id,

        @NotBlank(message = "Укажите id видео")
        String videoId
) {
}
