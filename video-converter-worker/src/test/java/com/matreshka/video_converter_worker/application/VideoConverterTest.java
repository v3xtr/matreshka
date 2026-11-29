package com.matreshka.video_converter_worker.application;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VideoConverterTest {

    private final VideoConverter converter = new VideoConverter();

    @Test
    void failsAndRemovesPartialOutputWhenConversionFails(@TempDir Path dir) throws Exception {
        File input = dir.resolve("missing.mp4").toFile();
        Path partial = Files.createFile(dir.resolve("output_missing.mp4"));

        assertThatThrownBy(() -> converter.convert(input)).isInstanceOf(RuntimeException.class);
        assertThat(partial).doesNotExist();
    }

    @Test
    void killsFfmpegAndRemovesPartialOutputOnTimeout(@TempDir Path dir) throws Exception {
        File input = Files.createFile(dir.resolve("input.mp4")).toFile();
        Path partial = Files.createFile(dir.resolve("output_input.mp4"));
        Process process = mock(Process.class);
        when(process.waitFor(10, TimeUnit.MINUTES)).thenReturn(false);
        VideoConverter spy = spy(converter);
        doReturn(process).when(spy).start(input, partial.toFile());

        assertThatThrownBy(() -> spy.convert(input)).isInstanceOf(RuntimeException.class);
        verify(process).destroyForcibly();
        assertThat(partial).doesNotExist();
    }

    @Test
    void discardsFfmpegOutputSoProcessCannotBlockOnFullPipe() {
        ProcessBuilder pb = converter.ffmpeg(new File("in.mp4"), new File("out.mp4"));

        assertThat(pb.redirectErrorStream()).isTrue();
        assertThat(pb.redirectOutput()).isEqualTo(ProcessBuilder.Redirect.DISCARD);
    }
}
