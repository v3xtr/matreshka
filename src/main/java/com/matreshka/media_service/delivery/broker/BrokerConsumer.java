package com.matreshka.media_service.delivery.broker;

import com.matreshka.media_service.application.port.IMediaService;
import com.matreshka.media_service.application.port.IUserService;
import com.matreshka.media_service.application.port.IVideoProcessingSaga;
import com.matreshka.media_service.delivery.broker.dto.MediaDeleteEvent;
import com.matreshka.media_service.delivery.broker.dto.VideoProcessedEvent;
import com.matreshka.media_service.delivery.broker.dto.VideoProcessingFailedEvent;
import com.matreshka.media_service.delivery.broker.dto.UserRegisteredEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.function.Consumer;

@Configuration
@RequiredArgsConstructor
@Slf4j
public class BrokerConsumer {

    private final IUserService userService;
    private final IMediaService mediaService;
    private final IVideoProcessingSaga videoProcessingSaga;

    @Bean
    public Consumer<UserRegisteredEvent> consumeUser() {
        return event -> {
            log.info("[Kafka Consumer] Received user update event for user {}", event.id());
            userService.processUser(event.id());
        };
    }

    @Bean
    public Consumer<UserRegisteredEvent> consumeUserCreated() {
        return event -> {
            log.info("[Kafka Consumer] Received user created event for user {}", event.id());
            userService.processUser(event.id());
        };
    }

    @Bean
    public Consumer<MediaDeleteEvent> consumeMediaDelete() {
        return event -> {
            log.info("[Kafka Consumer] Received media delete event for media {}", event.id());
            mediaService.deleteVideo(event);
        };
    }

    @Bean
    public Consumer<VideoProcessedEvent> mediaProcessed() {
        return event -> {
            log.info("[Kafka Consumer] Received video processing result for media {}", event.mediaId());
            videoProcessingSaga.onProcessed(event.mediaId(), event.s3Key(), event.cdnUrl());
        };
    }

    @Bean
    public Consumer<VideoProcessingFailedEvent> mediaProcessingFailed() {
        return event -> {
            log.warn("[Kafka Consumer] Received video processing failure for media {}", event.videoId());
            videoProcessingSaga.onFailed(event.videoId(), event.errorMessage());
        };
    }
}
