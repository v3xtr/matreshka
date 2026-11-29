package com.matreshka.feed_service.delivery.http.dto;

import jakarta.validation.constraints.NotBlank;

public record LikeRequestDTO(
        @NotBlank(message = "Идентификатор видео не может быть пустым")
        String videoId
) {
}
