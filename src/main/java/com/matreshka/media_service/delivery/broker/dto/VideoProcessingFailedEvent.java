package com.matreshka.media_service.delivery.broker.dto;

/** Failure event the video-converter-worker publishes to media-processor-error. */
public record VideoProcessingFailedEvent(
        String videoId,
        String errorMessage
) {
}
