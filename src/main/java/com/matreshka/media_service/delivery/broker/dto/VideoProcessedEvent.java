package com.matreshka.media_service.delivery.broker.dto;

public record VideoProcessedEvent(
        String id,
        String videoId,
        String s3Key,
        String cdnUrl
) {
    public String mediaId() {
        return id != null ? id : videoId;
    }
}
