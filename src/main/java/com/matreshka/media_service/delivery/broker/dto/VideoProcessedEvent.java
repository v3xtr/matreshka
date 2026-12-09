package com.matreshka.media_service.delivery.broker.dto;

/**
 * Success event on media-processor-result.
 * The worker sends "id" and "videoId" plus the converted file's s3Key and cdnUrl;
 * media-service's own mp4 shortcut sends "id" with the uploaded file's s3Key and cdnUrl.
 */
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
