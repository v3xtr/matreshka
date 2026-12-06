package com.matreshka.media_service.internal.configs;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "aws.s3")
public record S3Properties(Bucket bucket, String publicUrl, Duration presignUrlTtl) {

    public record Bucket(String name) {
    }
}
