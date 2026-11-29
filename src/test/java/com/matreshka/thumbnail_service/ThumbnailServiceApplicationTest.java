package com.matreshka.thumbnail_service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.rabbitmq.RabbitMQContainer;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "aws.s3.region=us-east-1",
        "aws.s3.access-key=test",
        "aws.s3.secret-key=test",
        "aws.s3.endpoint=http://localhost:9000",
        "aws.s3.bucket-name=test",
        "ffmpeg.path=/usr/bin/ffmpeg",
        "management.tracing.export.zipkin.endpoint=http://localhost:9411/api/v2/spans"
})
@Testcontainers(disabledWithoutDocker = true)
class ThumbnailServiceApplicationTest {

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:4-management-alpine");

    @Autowired
    private ApplicationContext context;

    @Test
    void contextLoads() {
        assertThat(context.getBean(ThumbnailServiceApplication.class)).isNotNull();
    }
}
