package com.matreshka.video_converter_worker;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "aws.s3.region=us-east-1",
        "aws.s3.access-key=test",
        "aws.s3.secret-key=test",
        "aws.s3.endpoint=http://localhost:9000",
        "aws.s3.public-url=http://localhost:9000/test",
        "aws.s3.bucket-name=test"
})
@Testcontainers(disabledWithoutDocker = true)
class VideoConverterWorkerApplicationTest {

    @Container
    static KafkaContainer kafka = new KafkaContainer("apache/kafka:3.9.1");

    @DynamicPropertySource
    static void kafkaProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        registry.add("spring.cloud.stream.kafka.binder.brokers", kafka::getBootstrapServers);
    }

    @Autowired
    private ApplicationContext context;

    @Test
    void contextLoads() {
        assertThat(context.getBean(VideoConverterWorkerApplication.class)).isNotNull();
    }
}
