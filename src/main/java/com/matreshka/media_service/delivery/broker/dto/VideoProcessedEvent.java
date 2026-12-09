package com.matreshka.media_service.delivery.broker.dto;

/**
 * Success event on media-processor-result. The worker sends both "id" and "videoId";
 * media-service's own mp4 shortcut sends only "id".
 */
public record VideoProcessedEvent(
        String id,
        String videoId
) {
    public String mediaId() {
        return id != null ? id : videoId;
    }
}
