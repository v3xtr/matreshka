package com.matreshka.media_service.delivery.http.dto;

import jakarta.validation.constraints.NotBlank;

public record UploadAbortRequestDTO(
        @NotBlank(message = "Укажите ключ файла")
        String s3Key,

        @NotBlank(message = "Укажите идентификатор загрузки")
        String uploadId
) {
}
