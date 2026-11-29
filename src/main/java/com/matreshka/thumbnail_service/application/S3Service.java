package com.matreshka.thumbnail_service.application;

import com.matreshka.thumbnail_service.application.port.IS3Service;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.core.sync.ResponseTransformer;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Service
@RequiredArgsConstructor
@Slf4j
public class S3Service implements IS3Service {

    private final S3Client s3Client;

    @Value("${aws.s3.bucket-name}")
    private String bucketName;

    @Override
    public Path downloadFile(String s3Key) throws IOException {
        Path tempFile = Files.createTempFile("video_", ".tmp");

        try {
            GetObjectRequest request = GetObjectRequest.builder()
                    .bucket(bucketName)
                    .key(s3Key)
                    .build();

            s3Client.getObject(request, ResponseTransformer.toFile(tempFile));

            return tempFile;

        } catch (Exception e) {
            Files.deleteIfExists(tempFile);
            log.error("Failed to download file from S3", e);
            throw e;
        }
    }

    @Override
    public String uploadFile(String s3Key, Path filePath) {
        PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(s3Key)
                .contentType("image/jpeg")
                .build();

        s3Client.putObject(putObjectRequest, RequestBody.fromFile(filePath));
        log.info("Thumbnail uploaded to S3: {}", s3Key);

        return s3Key;
    }
}
