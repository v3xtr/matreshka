package com.matreshka.video_converter_worker.delivery.broker;

import com.matreshka.video_converter_worker.delivery.broker.dto.VideoErrorEvent;
import com.matreshka.video_converter_worker.delivery.broker.dto.VideoEvent;
import com.matreshka.video_converter_worker.delivery.broker.dto.VideoResultEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.stream.function.StreamBridge;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BrokerProducerTest {

    @Mock
    private StreamBridge streamBridge;

    @InjectMocks
    private BrokerProducer producer;

    private static final VideoEvent SOURCE = new VideoEvent("video-1", "clip.mov", "desc", "mov", "raw/1.mov",
            "https://cdn/raw/1.mov", "thumbnails/1.jpg", "ADVERT_MEDIA", "video/quicktime", "user-1", "title", "advert-1");

    @Test
    void sendsSuccessEventToSuccessBinding() {
        when(streamBridge.send(anyString(), any())).thenReturn(true);

        producer.sendSuccess(SOURCE, "processed/1.mp4", "https://s3/bucket/processed/1.mp4");

        verify(streamBridge).send("video-success-out-0", new VideoResultEvent(
                "video-1", "processed/1.mp4", "SUCCESS",
                "video-1", "clip.mov", "desc", "mp4", "processed/1.mp4", "https://s3/bucket/processed/1.mp4",
                "thumbnails/1.jpg", "ADVERT_MEDIA", "video/mp4", "user-1", "title", "advert-1"));
    }

    @Test
    void sendsErrorEventToErrorBinding() {
        when(streamBridge.send(anyString(), any())).thenReturn(true);

        producer.sendError("video-1", "ffmpeg failed");

        verify(streamBridge).send("video-error-out-0", new VideoErrorEvent("video-1", "ffmpeg failed", "FAILED"));
    }

    @Test
    void doesNotThrowWhenBindingRejectsMessage() {
        when(streamBridge.send(anyString(), any())).thenReturn(false);

        assertThatCode(() -> {
            producer.sendSuccess(SOURCE, "processed/1.mp4", "https://s3/bucket/processed/1.mp4");
            producer.sendError("video-1", "boom");
        }).doesNotThrowAnyException();
    }
}
