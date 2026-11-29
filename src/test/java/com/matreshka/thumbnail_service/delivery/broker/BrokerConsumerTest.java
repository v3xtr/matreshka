package com.matreshka.thumbnail_service.delivery.broker;

import com.matreshka.thumbnail_service.application.port.IThumbnailService;
import com.matreshka.thumbnail_service.internal.model.MediaMessage;
import com.matreshka.thumbnail_service.internal.model.ThumbnailResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.stream.function.StreamBridge;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BrokerConsumerTest {

    @Mock
    private IThumbnailService thumbnailService;

    @Mock
    private StreamBridge streamBridge;

    @InjectMocks
    private BrokerConsumer brokerConsumer;

    private Consumer<MediaMessage> consumer;
    private Path video;

    @BeforeEach
    void setUp() throws Exception {
        consumer = brokerConsumer.consumeMedia();
        video = Files.createTempFile("video_test_", ".tmp");
    }

    @Test
    void generatesUploadsAndPublishesThumbnailThenCleansUp() throws Exception {
        when(thumbnailService.downloadVideo("videos/a.mp4")).thenReturn(video);

        consumer.accept(new MediaMessage("m1", null, "videos/a.mp4", "VIDEO"));

        ArgumentCaptor<String> thumbPath = ArgumentCaptor.forClass(String.class);
        verify(thumbnailService).generateThumbnail(eq(video.toString()), thumbPath.capture());
        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(thumbnailService).uploadFile(key.capture(), eq(Path.of(thumbPath.getValue())));
        assertThat(key.getValue()).startsWith("thumbnails/").endsWith(".jpg");
        verify(streamBridge).send("publishMedia-out-0", new ThumbnailResult("m1", key.getValue()));
        assertThat(video).doesNotExist();
        assertThat(Path.of(thumbPath.getValue())).doesNotExist();
    }

    @Test
    void skipsMessageWithoutMediaId() {
        consumer.accept(new MediaMessage(null, null, "videos/a.mp4", "VIDEO"));

        verifyNoInteractions(thumbnailService, streamBridge);
    }

    @Test
    void rethrowsAndCleansUpWhenGenerationFails() throws Exception {
        when(thumbnailService.downloadVideo("videos/a.mp4")).thenReturn(video);
        doThrow(new RuntimeException("ffmpeg")).when(thumbnailService).generateThumbnail(anyString(), anyString());

        assertThatThrownBy(() -> consumer.accept(new MediaMessage("m1", null, "videos/a.mp4", "VIDEO")))
                .isInstanceOf(RuntimeException.class);

        verify(thumbnailService, never()).uploadFile(anyString(), any());
        verifyNoInteractions(streamBridge);
        assertThat(video).doesNotExist();
    }

    @Test
    void rethrowsWhenDownloadFails() throws Exception {
        when(thumbnailService.downloadVideo("videos/a.mp4")).thenThrow(new IOException("s3"));

        assertThatThrownBy(() -> consumer.accept(new MediaMessage("m1", null, "videos/a.mp4", "VIDEO")))
                .hasCauseInstanceOf(IOException.class);

        verify(thumbnailService, never()).generateThumbnail(anyString(), anyString());
        verifyNoInteractions(streamBridge);
    }
}
