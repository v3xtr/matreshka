package com.matreshka.video_converter_worker.delivery.broker;

import com.matreshka.video_converter_worker.delivery.broker.dto.VideoErrorEvent;
import com.matreshka.video_converter_worker.delivery.broker.dto.VideoEvent;
import com.matreshka.video_converter_worker.delivery.broker.dto.VideoResultEvent;
import com.matreshka.video_converter_worker.delivery.broker.port.IBrokerProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class BrokerProducer implements IBrokerProducer {

    private final StreamBridge streamBridge;

    public void sendSuccess(VideoEvent source, String s3Key, String cdnUrl) {
        String videoId = source.id();
        log.info("Отправляю успешный результат для видео: {}", videoId);

        VideoResultEvent event = new VideoResultEvent(
                videoId, s3Key, "SUCCESS",
                videoId, source.fileName(), source.description(), "mp4", s3Key, cdnUrl,
                source.thumbnailUrl(), source.type(), "video/mp4", source.userId(), source.title(), source.advertId()
        );

        boolean sent = streamBridge.send("video-success-out-0", event);

        if(!sent){
            log.error("Не удалось отправить успешный результат для видео: {}", videoId);
        }
    }

    public void sendError(String videoId, String error) {
        log.error("Отправляю ошибку для видео {}: {}", videoId, error);

        VideoErrorEvent event = new VideoErrorEvent(videoId, error, "FAILED");

        boolean sent = streamBridge.send("video-error-out-0", event);

        if(!sent){
            log.error("Не удалось отправить ошибку для видео: {}", videoId);
        }
    }
}