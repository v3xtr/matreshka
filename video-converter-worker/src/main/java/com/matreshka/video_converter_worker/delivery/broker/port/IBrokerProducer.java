package com.matreshka.video_converter_worker.delivery.broker.port;

import com.matreshka.video_converter_worker.delivery.broker.dto.VideoEvent;

public interface IBrokerProducer {
    void sendSuccess(VideoEvent source, String s3Key, String cdnUrl);
    void sendError(String videoId, String error);
}
