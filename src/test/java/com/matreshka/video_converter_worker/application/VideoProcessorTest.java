package com.matreshka.video_converter_worker.application;

import com.matreshka.video_converter_worker.application.port.IS3Service;
import com.matreshka.video_converter_worker.application.port.IVideoConverter;
import com.matreshka.video_converter_worker.delivery.broker.dto.VideoEvent;
import com.matreshka.video_converter_worker.delivery.broker.port.IBrokerProducer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VideoProcessorTest {

    private static final VideoEvent EVENT = new VideoEvent("video-1", "clip.mov", "desc", "mov", "raw/video-1.mov", "https://cdn/raw/video-1.mov", "thumbnails/1.jpg", "ADVERT_MEDIA", "video/quicktime", "user-1", "title", "advert-1");

    @Mock
    private IS3Service s3;
    @Mock
    private IVideoConverter converter;
    @Mock
    private IBrokerProducer producer;

    @TempDir
    private Path dir;

    private VideoProcessor processor;
    private File input;
    private File output;

    @BeforeEach
    void setUp() throws IOException {
        input = Files.createFile(dir.resolve("input.mp4")).toFile();
        output = Files.createFile(dir.resolve("output.mp4")).toFile();
        ThreadPoolTaskExecutor cpuExecutor = mock(ThreadPoolTaskExecutor.class);
        lenient().doAnswer(inv -> {
            inv.<Runnable>getArgument(0).run();
            return null;
        }).when(cpuExecutor).execute(any(Runnable.class));
        processor = new VideoProcessor(s3, converter, producer, cpuExecutor, Runnable::run);
    }

    @Test
    void runsDownloadConvertUploadAndReportsSuccess() {
        when(s3.download(EVENT.s3Key())).thenReturn(input);
        when(converter.convert(input)).thenReturn(output);
        when(s3.upload(output, "user-1")).thenReturn("processed/result.mp4");
        when(s3.publicUrl("processed/result.mp4")).thenReturn("https://s3/bucket/processed/result.mp4");

        processor.processVideo(EVENT);

        InOrder order = inOrder(s3, converter, producer);
        order.verify(s3).download(EVENT.s3Key());
        order.verify(converter).convert(input);
        order.verify(s3).upload(output, "user-1");
        order.verify(producer).sendSuccess(EVENT, "processed/result.mp4", "https://s3/bucket/processed/result.mp4");
        verify(producer, never()).sendError(anyString(), anyString());
        assertThat(input).doesNotExist();
        assertThat(output).doesNotExist();
    }

    @Test
    void reportsErrorAndSkipsRemainingStagesWhenDownloadFails() {
        when(s3.download(EVENT.s3Key())).thenThrow(new RuntimeException("no such key"));

        processor.processVideo(EVENT);

        verifyNoInteractions(converter);
        verify(s3, never()).upload(any(), any());
        assertErrorReported("no such key");
    }

    @Test
    void reportsErrorWhenConversionFails() {
        when(s3.download(EVENT.s3Key())).thenReturn(input);
        when(converter.convert(input)).thenThrow(new RuntimeException("ffmpeg failed"));

        processor.processVideo(EVENT);

        verify(s3, never()).upload(any(), any());
        assertErrorReported("ffmpeg failed");
        assertThat(input).doesNotExist();
    }

    @Test
    void reportsErrorWhenUploadFails() {
        when(s3.download(EVENT.s3Key())).thenReturn(input);
        when(converter.convert(input)).thenReturn(output);
        when(s3.upload(output, "user-1")).thenThrow(new RuntimeException("upload refused"));

        processor.processVideo(EVENT);

        assertErrorReported("upload refused");
        assertThat(input).doesNotExist();
        assertThat(output).doesNotExist();
    }

    private void assertErrorReported(String cause) {
        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(producer).sendError(eq("video-1"), message.capture());
        verify(producer, never()).sendSuccess(any(), anyString(), anyString());
        assertThat(message.getValue()).contains(cause);
    }
}
