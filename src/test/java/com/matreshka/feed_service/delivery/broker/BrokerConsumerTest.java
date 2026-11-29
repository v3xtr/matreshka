package com.matreshka.feed_service.delivery.broker;

import tools.jackson.databind.ObjectMapper;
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
    void mediaProcessorResultParsesPlainJsonFromMediaService() {
        consumer.mediaProcessorResult().accept("""
                {"id":"11111111-1111-1111-1111-111111111111","fileName":"f","extension":"mp4","s3Key":"k",
                 "cdnUrl":"cdn","type":"VIDEOS","mimeType":"video/mp4","userId":"u","title":"t","advertId":null}
                """);

        ArgumentCaptor<MediaEvent> captor = ArgumentCaptor.forClass(MediaEvent.class);
        verify(videoService).processMedia(captor.capture());
        assertThat(captor.getValue().id()).isEqualTo("11111111-1111-1111-1111-111111111111");
        assertThat(captor.getValue().userId()).isEqualTo("u");
        assertThat(captor.getValue().cdnUrl()).isEqualTo("cdn");
    }

    @Test
    void mediaProcessorResultMapsVideoConverterWorkerResult() {
        consumer.mediaProcessorResult().accept("""
                {"videoId":"22222222-2222-2222-2222-222222222222","s3Url":"processed/v.mp4","status":"SUCCESS","id":"22222222-2222-2222-2222-222222222222","s3Key":"processed/v.mp4","cdnUrl":"converted","userId":"u1","advertId":"a"}
                """);

        ArgumentCaptor<MediaEvent> captor = ArgumentCaptor.forClass(MediaEvent.class);
        verify(videoService).processMedia(captor.capture());
        assertThat(captor.getValue().id()).isEqualTo("22222222-2222-2222-2222-222222222222");
        assertThat(captor.getValue().cdnUrl()).isEqualTo("converted");
        assertThat(captor.getValue().advertId()).isEqualTo("a");
        assertThat(captor.getValue().userId()).isEqualTo("u1");
        assertThat(captor.getValue().s3Key()).isEqualTo("processed/v.mp4");
    }

    @Test
    void mediaProcessorResultRejectsMalformedPayload() {
        assertThatThrownBy(() -> consumer.mediaProcessorResult().accept("not base64!"))
                .isInstanceOf(RuntimeException.class);
        verifyNoInteractions(videoService);
    }

    @Test
    void mediaDeleteParsesPlainJsonPublishedByFeed() {
        UUID id = UUID.randomUUID();

        consumer.mediaDelete().accept("{\"id\":\"" + id + "\",\"s3Key\":\"k\"}");

        verify(videoService).deleteVideo(new MediaDeleteEvent(id, "k"));
    }

    @Test
    void mediaDeleteRoundTripsWhatTheProducerSerializes() {
        MediaDeleteEvent event = new MediaDeleteEvent(UUID.randomUUID(), "k");
        ObjectMapper objectMapper = new ObjectMapper();

        consumer.mediaDelete().accept(objectMapper.writeValueAsString(event));

        verify(videoService).deleteVideo(event);
    }

    @Test
    void mediaDeleteRejectsMalformedPayload() {
        assertThatThrownBy(() -> consumer.mediaDelete().accept("not json!"))
                .isInstanceOf(RuntimeException.class);
        verifyNoInteractions(videoService);
    }

    @Test
    void mediaDeleteStillAcceptsLegacyBase64JsonFromMediaService() {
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
