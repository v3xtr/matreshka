package com.matreshka.media_service.delivery.http.dto;

public record UploadPartUrlDTO(
        int partNumber,
        String url
) {
}
