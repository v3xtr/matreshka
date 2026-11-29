package com.matreshka.media_service.application;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.net.URI;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class S3ServiceTest {

    @Mock
    private S3Presigner s3Presigner;
    @Mock
    private S3Client s3Client;

    @InjectMocks
    private S3Service s3Service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(s3Service, "bucketName", "bucket");
        ReflectionTestUtils.setField(s3Service, "publicBaseUrl", "https://s3/bucket/");
    }

    @Test
    void generatePresignedPutUrlSignsBucketKeyForTenMinutes() throws Exception {
        PresignedPutObjectRequest presigned = mock(PresignedPutObjectRequest.class);
        when(presigned.url()).thenReturn(URI.create("https://s3/bucket/key?sig").toURL());
        when(s3Presigner.presignPutObject(any(PutObjectPresignRequest.class))).thenReturn(presigned);

        assertThat(s3Service.generatePresignedPutUrl("key")).isEqualTo("https://s3/bucket/key?sig");

        ArgumentCaptor<PutObjectPresignRequest> captor = ArgumentCaptor.forClass(PutObjectPresignRequest.class);
        verify(s3Presigner).presignPutObject(captor.capture());
        assertThat(captor.getValue().signatureDuration()).isEqualTo(Duration.ofMinutes(10));
        assertThat(captor.getValue().putObjectRequest().bucket()).isEqualTo("bucket");
        assertThat(captor.getValue().putObjectRequest().key()).isEqualTo("key");
    }

    @Test
    void publicUrlJoinsBaseAndKey() {
        assertThat(s3Service.publicUrl("u1/videos/a.mp4")).isEqualTo("https://s3/bucket/u1/videos/a.mp4");
    }

    @Test
    void deleteObjectTargetsBucketKey() {
        s3Service.deleteObject("key");

        verify(s3Client).deleteObject(DeleteObjectRequest.builder().bucket("bucket").key("key").build());
    }
}
