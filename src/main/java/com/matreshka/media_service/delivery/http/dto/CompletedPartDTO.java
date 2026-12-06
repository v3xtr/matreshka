package com.matreshka.media_service.delivery.http.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public record CompletedPartDTO(
        @Positive(message = "Некорректный номер части")
        int partNumber,

        @NotBlank(message = "Укажите ETag части")
        String eTag
) {
}
