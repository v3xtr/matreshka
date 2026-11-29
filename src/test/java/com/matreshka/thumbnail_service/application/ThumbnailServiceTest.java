package com.matreshka.thumbnail_service.application;

import com.matreshka.thumbnail_service.application.port.IS3Service;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ThumbnailServiceTest {

    @Mock
    private IS3Service s3Service;

    @InjectMocks
    private ThumbnailService thumbnailService;

    @Test
    void delegatesDownloadToS3() throws Exception {
        Path video = Path.of("/tmp/video.tmp");
        when(s3Service.downloadFile("videos/a.mp4")).thenReturn(video);

        assertThat(thumbnailService.downloadVideo("videos/a.mp4")).isEqualTo(video);
    }

    @Test
    void delegatesUploadToS3() {
        Path thumb = Path.of("/tmp/t.jpg");
        when(s3Service.uploadFile("thumbnails/t.jpg", thumb)).thenReturn("thumbnails/t.jpg");

        assertThat(thumbnailService.uploadFile("thumbnails/t.jpg", thumb)).isEqualTo("thumbnails/t.jpg");
        verify(s3Service).uploadFile("thumbnails/t.jpg", thumb);
    }

    @Test
    void wrapsFfmpegFailure() {
        ReflectionTestUtils.setField(thumbnailService, "ffmpegPath", "/nonexistent/ffmpeg");

        assertThatThrownBy(() -> thumbnailService.generateThumbnail("in.mp4", "out.jpg"))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Failed to generate thumbnail");
    }
}
