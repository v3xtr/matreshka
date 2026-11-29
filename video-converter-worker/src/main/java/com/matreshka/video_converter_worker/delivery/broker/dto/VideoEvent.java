package com.matreshka.video_converter_worker.delivery.broker.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record VideoEvent(
        @JsonAlias("videoId") String id,
        String fileName,
        String description,
        String extension,
        @JsonAlias("url") String s3Key,
        String cdnUrl,
        String thumbnailUrl,
        String type,
        String mimeType,
        String userId,
        String title,
        String advertId
) {
}
