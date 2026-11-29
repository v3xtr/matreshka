package com.matreshka.video_converter_worker.delivery.broker;

import com.matreshka.video_converter_worker.application.port.IVideoProcessor;
import com.matreshka.video_converter_worker.delivery.broker.dto.VideoEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class BrokerConsumerTest {

    @Mock
    private IVideoProcessor videoProcessor;

    @InjectMocks
    private BrokerConsumer consumer;

    @Test
    void delegatesConsumedEventToProcessor() {
        VideoEvent event = new VideoEvent("video-1", "clip.mov", "desc", "mov", "raw/1.mov", null, null, "ADVERT_MEDIA", "video/quicktime", "user-1", "title", "advert-1");

        consumer.consumeMessage().accept(event);

        verify(videoProcessor).processVideo(event);
    }
}
