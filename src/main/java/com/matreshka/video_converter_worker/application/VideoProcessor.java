package com.matreshka.video_converter_worker.application;


import com.matreshka.video_converter_worker.application.port.IS3Service;
import com.matreshka.video_converter_worker.application.port.IVideoConverter;
import com.matreshka.video_converter_worker.application.port.IVideoProcessor;
import com.matreshka.video_converter_worker.delivery.broker.dto.VideoEvent;
import com.matreshka.video_converter_worker.delivery.broker.port.IBrokerProducer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Service
@Slf4j
public class VideoProcessor implements IVideoProcessor {

    private final IS3Service s3;
    private final IVideoConverter videoConverter;
    private final IBrokerProducer brokerProducer;
    private final ThreadPoolTaskExecutor cpuExecutor;
    private final Executor ioExecutor;

    public VideoProcessor(
            IS3Service s3,
            IVideoConverter videoConverter,
            IBrokerProducer brokerProducer,
            @Qualifier("videoCpuExecutor") ThreadPoolTaskExecutor cpuExecutor,
            @Qualifier("ioExecutor") Executor ioExecutor
    ) {
        this.s3 = s3;
        this.videoConverter = videoConverter;
        this.brokerProducer = brokerProducer;
        this.cpuExecutor = cpuExecutor;
        this.ioExecutor = ioExecutor;
    }

    @Override
    public void processVideo(VideoEvent event) {
        log.info("Starting pipeline for video: {}", event.id());

        CompletableFuture.supplyAsync(() -> s3.download(event.s3Key()), ioExecutor)
                .thenApplyAsync(input -> {
                    try {
                        return videoConverter.convert(input);
                    } finally {
                        input.delete();
                    }
                }, cpuExecutor)
                .thenApplyAsync(output -> {
                    try {
                        return s3.upload(output, event.userId());
                    } finally {
                        output.delete();
                    }
                }, ioExecutor)
                .thenAccept(s3Key -> {
                    brokerProducer.sendSuccess(event, s3Key, s3.publicUrl(s3Key));
                    log.info("Pipeline succeeded, result: {}", s3Key);
                })
                .exceptionally(ex -> {
                    log.error("Pipeline failed for {}: {}", event.id(), ex.getMessage());
                    brokerProducer.sendError(event.id(), ex.getMessage());
                    return null;
                });
    }
}
