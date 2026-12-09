package com.matreshka.media_service.delivery.broker.dto;

public record VideoProcessedEvent(
        String id,
        String videoId
) {
    public String mediaId() {
        return id != null ? id : videoId;
    }
}
