package com.matreshka.video_converter_worker.application;

import com.matreshka.video_converter_worker.application.port.IVideoConverter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class VideoConverter implements IVideoConverter {

    public File convert(File inputFile) {
        log.info("Начало конвертации: {}", inputFile.getName());
        File outputFile = new File(inputFile.getParent(), "output_" + inputFile.getName());

        try {
            Process process = start(inputFile, outputFile);

            if (!process.waitFor(10, TimeUnit.MINUTES)) {
                process.destroyForcibly();
                throw new RuntimeException("Таймаут FFmpeg при конвертации " + inputFile.getName());
            }

            if (process.exitValue() != 0) {
                throw new RuntimeException("Ошибка FFmpeg при конвертации " + inputFile.getName());
            }

            log.info("Конвертация завершена: {}", outputFile.getName());
            return outputFile;
        } catch (Exception e) {
            log.error("Критическая ошибка конвертации", e);
            outputFile.delete();
            throw new RuntimeException(e);
        }
    }

    Process start(File inputFile, File outputFile) throws IOException {
        return ffmpeg(inputFile, outputFile).start();
    }

    ProcessBuilder ffmpeg(File inputFile, File outputFile) {
        return new ProcessBuilder(
                "ffmpeg", "-y", "-i", inputFile.getAbsolutePath(),
                "-c:v", "libx264", "-c:a", "aac", outputFile.getAbsolutePath()
        )
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD);
    }
}