package com.matreshka.media_service.application.port;

import java.time.Duration;

public interface IVideoProcessingSaga {
    void onProcessed(String mediaId, String processedKey, String cdnUrl);
    void onFailed(String mediaId, String reason);
    int failTimedOut(Duration timeout, int batchSize);
}
