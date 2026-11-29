package com.matreshka.media_service.delivery.broker;

import com.matreshka.media_service.delivery.broker.dto.MediaDeleteEvent;
import com.matreshka.media_service.delivery.http.dto.MediaResponseDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.stream.function.StreamBridge;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BrokerProducerTest {

    @Mock
    private StreamBridge streamBridge;

    @InjectMocks
    private BrokerProducer brokerProducer;

    @Test
    void mp4GoesToSuccessBinding() {
        MediaResponseDTO event = event("mp4", "VIDEOS");
        when(streamBridge.send(anyString(), any())).thenReturn(true);

        brokerProducer.publishMedia(List.of(event));

        verify(streamBridge).send("videoSuccessBinding-out-0", event);
        verifyNoMoreInteractions(streamBridge);
    }

    @Test
    void nonMp4GoesToProcessBinding() {
        MediaResponseDTO event = event("mov", "VIDEOS");
        when(streamBridge.send(anyString(), any())).thenReturn(true);

        brokerProducer.publishMedia(List.of(event));

        verify(streamBridge).send("videoProcessBinding-out-0", event);
        verifyNoMoreInteractions(streamBridge);
    }

    @Test
    void missingExtensionGoesToProcessBinding() {
        MediaResponseDTO event = event(null, "VIDEOS");
        when(streamBridge.send(anyString(), any())).thenReturn(true);

        brokerProducer.publishMedia(List.of(event));

        verify(streamBridge).send("videoProcessBinding-out-0", event);
    }

    @Test
    void chatMediaAlsoGoesToChatBinding() {
        MediaResponseDTO event = event("mp4", "CHAT_MEDIA");
        when(streamBridge.send(anyString(), any())).thenReturn(true);

        brokerProducer.publishMedia(List.of(event));

        verify(streamBridge).send("videoSuccessBinding-out-0", event);
        verify(streamBridge).send("chatMediaBinding-out-0", event);
    }

    @Test
    void publishFailsWhenBindingRejects() {
        when(streamBridge.send(anyString(), any())).thenReturn(false);

        assertThatThrownBy(() -> brokerProducer.publishMedia(List.of(event("mp4", "VIDEOS"))))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void deleteMediaSendsToDeleteBinding() {
        MediaDeleteEvent event = new MediaDeleteEvent(UUID.randomUUID(), "k");
        when(streamBridge.send("deleteMediaBinding-out-0", event)).thenReturn(true);

        brokerProducer.deleteMedia(event);

        verify(streamBridge).send("deleteMediaBinding-out-0", event);
    }

    @Test
    void deleteMediaFailsWhenBindingRejects() {
        MediaDeleteEvent event = new MediaDeleteEvent(null, "k");
        when(streamBridge.send("deleteMediaBinding-out-0", event)).thenReturn(false);

        assertThatThrownBy(() -> brokerProducer.deleteMedia(event)).isInstanceOf(RuntimeException.class);
    }

    private static MediaResponseDTO event(String extension, String type) {
        return new MediaResponseDTO("1", "f", "d", extension, "k", null, null, type, "video/" + extension, "u1", "t", "ad1");
    }
}
