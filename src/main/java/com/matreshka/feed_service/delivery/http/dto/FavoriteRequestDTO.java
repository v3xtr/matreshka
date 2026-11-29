package com.matreshka.feed_service.delivery.http.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record FavoriteRequestDTO(
        @NotBlank(message = "Идентификатор видео не может быть пустым")
        @NotNull(message = "Идентификатор видео не может быть пустым")
        String videoId
) {}