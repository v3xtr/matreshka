package com.matreshka.media_service.delivery.http.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public record UploadInitRequestDTO(
        String fileName,

        @NotBlank(message = "Укажите тип файла")
        String type,

        @Positive(message = "Размер файла должен быть больше нуля")
        long size
) {
}
