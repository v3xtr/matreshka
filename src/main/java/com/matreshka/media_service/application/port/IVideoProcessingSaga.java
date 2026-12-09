package com.matreshka.media_service.application.port;

import java.time.Duration;

public interface IVideoProcessingSaga {
    void onProcessed(String mediaId);
    void onFailed(String mediaId, String reason);
    int failTimedOut(Duration timeout, int batchSize);
}
