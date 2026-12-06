package com.matreshka.media_service.delivery.http.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record UploadCompleteRequestDTO(
        @NotBlank(message = "Укажите ключ файла")
        String s3Key,

        @NotBlank(message = "Укажите идентификатор загрузки")
        String uploadId,

        @NotEmpty(message = "Не переданы части файла")
        List<@Valid CompletedPartDTO> parts
) {
}
