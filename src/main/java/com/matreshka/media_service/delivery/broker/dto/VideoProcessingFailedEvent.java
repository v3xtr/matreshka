package com.matreshka.media_service.delivery.broker.dto;

public record VideoProcessingFailedEvent(
        String videoId,
        String errorMessage
) {
}
