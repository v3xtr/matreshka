package com.matreshka.media_service.internal.configs;

import com.matreshka.media_service.application.port.IVideoProcessingSaga;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Saga timeout: a video that got no success or error event in time (worker crashed mid-job,
 * the job event was never published, the result was lost) is failed and compensated.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProcessingTimeoutSweeper {

    private static final int BATCH_SIZE = 50;

    private final IVideoProcessingSaga videoProcessingSaga;

    @Value("${media.processing.timeout:PT2H}")
    private Duration timeout;

    @Scheduled(
            initialDelayString = "${media.processing.sweep-interval:PT5M}",
            fixedDelayString = "${media.processing.sweep-interval:PT5M}"
    )
    public void failStuckVideos() {
        int failed = videoProcessingSaga.failTimedOut(timeout, BATCH_SIZE);
        if (failed > 0) {
            log.warn("Timed out {} video(s) stuck in PROCESSING for more than {}", failed, timeout);
        }
    }
}
