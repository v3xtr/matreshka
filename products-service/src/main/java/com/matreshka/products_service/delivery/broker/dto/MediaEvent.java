package com.matreshka.products_service.delivery.broker.dto;

import com.fasterxml.jackson.annotation.JsonAlias;

import java.time.LocalDateTime;

public record MediaEvent(
        @JsonAlias("videoId")
        String id,
        String fileName,
        String s3Key,
        String url,
        String cdnUrl,
        String thumbnailUrl,
        String type,
        String mimeType,
        String userId,
        String advertId,
        LocalDateTime publishedAt,
        LocalDateTime createdAt
) {
}
