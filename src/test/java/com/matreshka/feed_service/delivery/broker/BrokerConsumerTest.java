package com.matreshka.feed_service.delivery.broker;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matreshka.feed_service.application.port.IUserService;
import com.matreshka.feed_service.application.port.IVideoService;
import com.matreshka.feed_service.delivery.broker.dto.MediaDeleteEvent;
import com.matreshka.feed_service.delivery.broker.dto.MediaEvent;
import com.matreshka.feed_service.delivery.broker.dto.UserRegisteredEvent;
import com.matreshka.feed_service.delivery.broker.dto.UserUpdatedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class BrokerConsumerTest {

    @Mock IUserService userService;
    @Mock IVideoService videoService;
    BrokerConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new BrokerConsumer(userService, videoService, new ObjectMapper());
    }

    private static String quotedBase64(String json) {
        return "\"" + Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8)) + "\"";
    }

    @Test
    void mediaProcessorResultDecodesBase64JsonIntoMediaEvent() {
        consumer.mediaProcessorResult().accept(quotedBase64("""
                {"id":"11111111-1111-1111-1111-111111111111","userId":"u","cdnUrl":"cdn","title":"t"}
                """));

        ArgumentCaptor<MediaEvent> captor = ArgumentCaptor.forClass(MediaEvent.class);
        verify(videoService).processMedia(captor.capture());
        assertThat(captor.getValue().userId()).isEqualTo("u");
        assertThat(captor.getValue().cdnUrl()).isEqualTo("cdn");
    }

    @Test
    void mediaProcessorResultRejectsMalformedPayload() {
        assertThatThrownBy(() -> consumer.mediaProcessorResult().accept("not base64!"))
                .isInstanceOf(RuntimeException.class);
        verifyNoInteractions(videoService);
    }

    @Test
    void mediaDeleteDecodesBase64JsonIntoDeleteEvent() {
        UUID id = UUID.randomUUID();

        consumer.mediaDelete().accept(quotedBase64("{\"id\":\"" + id + "\",\"s3Key\":\"k\"}"));

        verify(videoService).deleteVideo(new MediaDeleteEvent(id, "k"));
    }

    @Test
    void userEventsAreDelegated() {
        UserRegisteredEvent registered = new UserRegisteredEvent("id", "n", "a");
        UserUpdatedEvent updated = new UserUpdatedEvent("id", "a", "n", "5");

        consumer.consumeUser().accept(registered);
        consumer.consumeUpdatedUser().accept(updated);

        verify(userService).processUser(registered);
        verify(userService).processUpdatedUser(updated);
    }
}
