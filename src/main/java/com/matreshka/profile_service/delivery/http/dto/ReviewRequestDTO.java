package com.matreshka.profile_service.delivery.http.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReviewRequestDTO(
        @NotBlank(message = "Укажите пользователя")
        String targetUserId,

        String authorId,

        @NotNull(message = "Укажите оценку")
        @Min(value = 1, message = "Оценка должна быть от 1 до 5")
        @Max(value = 5, message = "Оценка должна быть от 1 до 5")
        Integer ratingValue,

        @Size(max = 2000, message = "Отзыв не может быть длиннее 2000 символов")
        String comment
) {
}
