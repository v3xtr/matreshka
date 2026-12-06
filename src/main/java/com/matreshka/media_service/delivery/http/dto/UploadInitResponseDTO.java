package com.matreshka.media_service.delivery.http.dto;

import java.util.List;

public record UploadInitResponseDTO(
        String uploadId,
        String s3Key,
        long partSize,
        List<UploadPartUrlDTO> parts
) {
}
