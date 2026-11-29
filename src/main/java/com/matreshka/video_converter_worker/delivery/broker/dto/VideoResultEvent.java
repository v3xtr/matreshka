package com.matreshka.video_converter_worker.delivery.broker.dto;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

@JsonPropertyOrder({"videoId", "s3Url", "status", "id", "fileName", "description", "extension", "s3Key", "cdnUrl",
        "thumbnailUrl", "type", "mimeType", "userId", "title", "advertId"})
public record VideoResultEvent(
        String videoId,
        String s3Url,
        String status,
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
) {}
