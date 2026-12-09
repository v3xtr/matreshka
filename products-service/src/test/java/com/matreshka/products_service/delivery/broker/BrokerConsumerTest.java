package com.matreshka.products_service.delivery.broker;

import tools.jackson.databind.ObjectMapper;
import com.matreshka.products_service.application.port.IMediaService;
import com.matreshka.products_service.application.port.IUserService;
import com.matreshka.products_service.delivery.broker.dto.MediaDeleteEvent;
import com.matreshka.products_service.delivery.broker.dto.MediaEvent;
import com.matreshka.products_service.delivery.broker.dto.UserRegisteredEvent;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BrokerConsumerTest {

    private final IUserService userService = mock(IUserService.class);
    private final IMediaService mediaService = mock(IMediaService.class);
    private final BrokerConsumer consumer = new BrokerConsumer(userService, mediaService, new ObjectMapper());

    @Test
    void decodesQuotedBase64MediaResult() {
        String json = "{\"id\":\"m1\",\"cdnUrl\":\"cdn\",\"advertId\":\"a1\"}";
        String payload = "\"" + Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8)) + "\"";

        consumer.mediaProcessorResult().accept(payload);

        ArgumentCaptor<MediaEvent> event = ArgumentCaptor.forClass(MediaEvent.class);
        verify(mediaService).processMedia(event.capture());
        assertThat(event.getValue().id()).isEqualTo("m1");
        assertThat(event.getValue().cdnUrl()).isEqualTo("cdn");
        assertThat(event.getValue().advertId()).isEqualTo("a1");
    }

    @Test
    void parsesPlainJsonMediaResultFromMediaService() {
        String json = "{\"id\":\"m1\",\"cdnUrl\":\"cdn\",\"advertId\":\"a1\",\"extension\":\"mp4\",\"title\":\"t\"}";

        consumer.mediaProcessorResult().accept(json);

        ArgumentCaptor<MediaEvent> event = ArgumentCaptor.forClass(MediaEvent.class);
        verify(mediaService).processMedia(event.capture());
        assertThat(event.getValue().id()).isEqualTo("m1");
        assertThat(event.getValue().cdnUrl()).isEqualTo("cdn");
    }

    @Test
    void parsesVideoConverterResultFields() {
        String json = "{\"videoId\":\"m1\",\"s3Url\":\"processed/m1.mp4\",\"status\":\"SUCCESS\",\"id\":\"m1\",\"s3Key\":\"processed/m1.mp4\",\"cdnUrl\":\"cdn\",\"advertId\":\"a1\"}";

        consumer.mediaProcessorResult().accept(json);

        ArgumentCaptor<MediaEvent> event = ArgumentCaptor.forClass(MediaEvent.class);
        verify(mediaService).processMedia(event.capture());
        assertThat(event.getValue().id()).isEqualTo("m1");
        assertThat(event.getValue().cdnUrl()).isEqualTo("cdn");
        assertThat(event.getValue().advertId()).isEqualTo("a1");
    }

    @Test
    void malformedMediaResultIsRethrownForRetryAndDlq() {
        assertThatThrownBy(() -> consumer.mediaProcessorResult().accept("%%%")).isInstanceOf(RuntimeException.class);
        verifyNoInteractions(mediaService);
    }

    @Test
    void processingFailureIsRethrownForRetryAndDlq() {
        String payload = Base64.getEncoder().encodeToString("{\"id\":\"m1\"}".getBytes(StandardCharsets.UTF_8));
        doThrow(new IllegalStateException("db down")).when(mediaService).processMedia(any());

        assertThatThrownBy(() -> consumer.mediaProcessorResult().accept(payload))
                .isInstanceOf(RuntimeException.class)
                .hasRootCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    void userCreatedIsDelegated() {
        UserRegisteredEvent event = new UserRegisteredEvent("u1");

        consumer.consumeUserCreated().accept(event);

        verify(userService).processUser(event);
    }

    @Test
    void mediaDeleteDeletesByMediaId() {
        UUID id = UUID.randomUUID();

        consumer.mediaDelete().accept(new MediaDeleteEvent(id, "u1/videos/a.mp4"));

        verify(mediaService).deleteMedia(id.toString());
    }

    @Test
    void mediaDeleteWithoutIdIsIgnored() {
        consumer.mediaDelete().accept(new MediaDeleteEvent(null, "u1/videos/a.mp4"));

        verifyNoInteractions(mediaService);
    }
}
