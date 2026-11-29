package com.matreshka.feed_service.delivery.broker.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record MediaEvent(
        @JsonAlias("videoId")
        String id,
        String fileName,
        String description,
        String extension,
        String s3Key,
        String cdnUrl,
        String thumbnailUrl,
        String type,
        String mimeType,
        String userId,
        String title,
        String advertId
) {
}
