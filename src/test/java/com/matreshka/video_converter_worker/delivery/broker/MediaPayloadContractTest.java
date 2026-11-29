package com.matreshka.video_converter_worker.delivery.broker;

import com.matreshka.video_converter_worker.application.port.IVideoProcessor;
import com.matreshka.video_converter_worker.delivery.broker.dto.VideoEvent;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.stream.binder.test.InputDestination;
import org.springframework.cloud.stream.binder.test.OutputDestination;
import org.springframework.cloud.stream.binder.test.TestChannelBinderConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

@SpringBootTest(properties = {
        "aws.s3.region=us-east-1",
        "aws.s3.access-key=test",
        "aws.s3.secret-key=test",
        "aws.s3.endpoint=http://localhost:9000",
        "aws.s3.public-url=http://localhost:9000/test",
        "aws.s3.bucket-name=test",
        "spring.kafka.bootstrap-servers=localhost:9092",
        "spring.cloud.stream.kafka.binder.brokers=localhost:9092"
})
@Import(TestChannelBinderConfiguration.class)
class MediaPayloadContractTest {

    private static final String MEDIA_RESPONSE_JSON = """
            {"id":"6f1c2a9e-1b7d-4c55-9a43-0d6c8e2f7b10","fileName":"clip.mov","description":"desc",\
            "extension":"mov","s3Key":"raw/6f1c2a9e.mov","cdnUrl":"https://cdn.example.com/raw/6f1c2a9e.mov",\
            "thumbnailUrl":"thumbnails/1.jpg","type":"ADVERT_MEDIA","mimeType":"video/quicktime",\
            "userId":"user-1","title":"title","advertId":"advert-42"}""";

    private static final VideoEvent SOURCE = new VideoEvent("6f1c2a9e-1b7d-4c55-9a43-0d6c8e2f7b10", "clip.mov",
            "desc", "mov", "raw/6f1c2a9e.mov", "https://cdn.example.com/raw/6f1c2a9e.mov", "thumbnails/1.jpg",
            "ADVERT_MEDIA", "video/quicktime", "user-1", "title", "advert-42");

    @Autowired
    private InputDestination input;

    @Autowired
    private OutputDestination output;

    @Autowired
    private BrokerProducer brokerProducer;

    @MockitoBean
    private IVideoProcessor videoProcessor;

    @Test
    void consumesMediaResponseDtoPublishedByMediaService() {
        input.send(MessageBuilder.withPayload(MEDIA_RESPONSE_JSON.getBytes(StandardCharsets.UTF_8))
                .setHeader("contentType", "application/json")
                .build(), "media-processor-process");

        ArgumentCaptor<VideoEvent> captor = ArgumentCaptor.forClass(VideoEvent.class);
        verify(videoProcessor, timeout(5000)).processVideo(captor.capture());
        assertThat(captor.getValue()).isEqualTo(SOURCE);
    }

    @Test
    void publishesConvertedMediaAsPlainJsonInMediaResponseShape() {
        brokerProducer.sendSuccess(SOURCE, "processed/video-1.mp4", "https://s3.example.com/bucket/processed/video-1.mp4");

        Message<byte[]> message = output.receive(5000, "media-processor-result");
        JsonMapper mapper = JsonMapper.builder().build();
        JsonNode json = mapper.readTree(message.getPayload());

        assertThat(json.isObject()).isTrue();
        assertThat(json.get("videoId").asString()).isEqualTo("6f1c2a9e-1b7d-4c55-9a43-0d6c8e2f7b10");
        assertThat(json.get("s3Url").asString()).isEqualTo("processed/video-1.mp4");
        assertThat(json.get("status").asString()).isEqualTo("SUCCESS");

        ConsumerMediaEvent consumed = mapper.readValue(message.getPayload(), ConsumerMediaEvent.class);
        assertThat(consumed).isEqualTo(new ConsumerMediaEvent(
                "6f1c2a9e-1b7d-4c55-9a43-0d6c8e2f7b10", "clip.mov", "desc", "mp4", "processed/video-1.mp4",
                "https://s3.example.com/bucket/processed/video-1.mp4", "thumbnails/1.jpg", "ADVERT_MEDIA",
                "video/mp4", "user-1", "title", "advert-42"));
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ConsumerMediaEvent(
            @JsonAlias("videoId") String id,
            String fileName,
            String description,
            String extension,
            String s3Key,
            @JsonAlias("s3Url") String cdnUrl,
            String thumbnailUrl,
            String type,
            String mimeType,
            String userId,
            String title,
            String advertId
    ) {
    }
}
