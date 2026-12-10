package com.matreshka.feed_service.delivery.broker;

import tools.jackson.databind.ObjectMapper;
import com.matreshka.feed_service.application.port.IUserService;
import com.matreshka.feed_service.application.port.IVideoService;
import com.matreshka.feed_service.delivery.broker.dto.MediaDeleteEvent;
import com.matreshka.feed_service.delivery.broker.dto.MediaEvent;
import com.matreshka.feed_service.delivery.broker.dto.UserRegisteredEvent;
import com.matreshka.feed_service.delivery.broker.dto.UserUpdatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Service;

import java.util.Base64;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
@Slf4j
public class BrokerConsumer {

    private final IUserService userService;
    private final IVideoService videoService;
    private final ObjectMapper objectMapper;

    @Bean
    public Consumer<UserRegisteredEvent> consumeUser(){
        return userRegisteredEvent -> {
            log.info("Received user created event for user {}", userRegisteredEvent.id());
            userService.processUser(userRegisteredEvent);
        };
    }

    @Bean
    public Consumer<String> mediaProcessorResult() {
        return payload -> {
            log.info("Received media processor result, payload length: {}", payload.length());
            try {
                MediaEvent mediaEvent = parsePayload(payload, MediaEvent.class);
                log.info("Parsed media processor result for media {}", mediaEvent.id());

                videoService.processMedia(mediaEvent);
            } catch (Exception e) {
                log.error("Failed to parse MediaEvent", e);
                throw new RuntimeException(e);
            }
        };
    }

    @Bean
    public Consumer<UserUpdatedEvent> consumeUpdatedUser(){
        return userUpdatedEvent -> {
            log.info("Received updated user event: {}", userUpdatedEvent);
            userService.processUpdatedUser(userUpdatedEvent);
        };
    }

    @Bean
    public Consumer<String> mediaDelete(){
        return payload -> {
            try{
                MediaDeleteEvent mediaDeleteEvent = parsePayload(payload, MediaDeleteEvent.class);
                log.info("Successfully parsed MediaDeleteEvent: {}", mediaDeleteEvent);

                videoService.deleteVideo(mediaDeleteEvent);

            }catch (Exception e){
                log.error("Failed to parse MediaDeleteEvent", e);
                throw new RuntimeException(e);
            }
        };
    }

    private <T> T parsePayload(String payload, Class<T> type) {
        String trimmed = payload.trim();
        if (trimmed.startsWith("{")) {
            return objectMapper.readValue(trimmed, type);
        }
        byte[] decodedBytes = Base64.getDecoder().decode(trimmed.replace("\"", ""));
        return objectMapper.readValue(decodedBytes, type);
    }
}