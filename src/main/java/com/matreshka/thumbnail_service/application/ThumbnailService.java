package com.matreshka.thumbnail_service.application;

import com.matreshka.thumbnail_service.application.port.IS3Service;
import com.matreshka.thumbnail_service.application.port.IThumbnailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.bramp.ffmpeg.FFmpeg;
import net.bramp.ffmpeg.FFmpegExecutor;
import net.bramp.ffmpeg.builder.FFmpegBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class ThumbnailService implements IThumbnailService {

    @Value("${ffmpeg.path}")
    private String ffmpegPath;

    private final IS3Service s3Service;

    public void generateThumbnail(String inputPath, String outputPath) {
        try {
            FFmpeg ffmpeg = new FFmpeg(ffmpegPath);
            FFmpegBuilder builder = new FFmpegBuilder()
                    .setInput(inputPath)
                    .addOutput(outputPath)
                    .setFrames(1)
                    .setStartOffset(2, TimeUnit.SECONDS)
                    .setVideoFilter("scale=640:-1")
                    .setFormat("image2")
                    .done();

            FFmpegExecutor executor = new FFmpegExecutor(ffmpeg);
            executor.createJob(builder).run();

            log.info("Thumbnail created: {}", outputPath);
        } catch (Exception e) {
            log.error("FFmpeg failed to create thumbnail {}", outputPath, e);
            throw new RuntimeException("Failed to generate thumbnail", e);
        }
    }

    public Path downloadVideo(String s3Key) throws IOException {
        return s3Service.downloadFile(s3Key);
    }

    public String uploadFile(String s3Key, Path filePath){
        return s3Service.uploadFile(s3Key, filePath);
    }
}
