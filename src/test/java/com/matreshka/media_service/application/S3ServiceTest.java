package com.matreshka.media_service.application;

import com.matreshka.media_service.delivery.http.dto.CompletedPartDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.AbortMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompletedPart;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadResponse;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedUploadPartRequest;
import software.amazon.awssdk.services.s3.presigner.model.UploadPartPresignRequest;

import java.net.URI;
import java.time.Duration;
import java.util.List;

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
        ReflectionTestUtils.setField(s3Service, "urlTtl", Duration.ofHours(1));
    }

    @Test
    void createMultipartUploadReturnsUploadIdWithContentType() {
        when(s3Client.createMultipartUpload(any(CreateMultipartUploadRequest.class)))
                .thenReturn(CreateMultipartUploadResponse.builder().uploadId("up-1").build());

        assertThat(s3Service.createMultipartUpload("key", "video/mp4")).isEqualTo("up-1");

        ArgumentCaptor<CreateMultipartUploadRequest> captor = ArgumentCaptor.forClass(CreateMultipartUploadRequest.class);
        verify(s3Client).createMultipartUpload(captor.capture());
        assertThat(captor.getValue().bucket()).isEqualTo("bucket");
        assertThat(captor.getValue().key()).isEqualTo("key");
        assertThat(captor.getValue().contentType()).isEqualTo("video/mp4");
    }

    @Test
    void presignUploadPartSignsPartForConfiguredTtl() throws Exception {
        PresignedUploadPartRequest presigned = mock(PresignedUploadPartRequest.class);
        when(presigned.url()).thenReturn(URI.create("https://s3/bucket/key?partNumber=2&sig").toURL());
        when(s3Presigner.presignUploadPart(any(UploadPartPresignRequest.class))).thenReturn(presigned);

        assertThat(s3Service.presignUploadPart("key", "up-1", 2)).isEqualTo("https://s3/bucket/key?partNumber=2&sig");

        ArgumentCaptor<UploadPartPresignRequest> captor = ArgumentCaptor.forClass(UploadPartPresignRequest.class);
        verify(s3Presigner).presignUploadPart(captor.capture());
        assertThat(captor.getValue().signatureDuration()).isEqualTo(Duration.ofHours(1));
        assertThat(captor.getValue().uploadPartRequest().uploadId()).isEqualTo("up-1");
        assertThat(captor.getValue().uploadPartRequest().partNumber()).isEqualTo(2);
        assertThat(captor.getValue().uploadPartRequest().key()).isEqualTo("key");
    }

    @Test
    void completeMultipartUploadSendsPartsInOrder() {
        s3Service.completeMultipartUpload("key", "up-1", List.of(new CompletedPartDTO(2, "e2"), new CompletedPartDTO(1, "e1")));

        ArgumentCaptor<CompleteMultipartUploadRequest> captor = ArgumentCaptor.forClass(CompleteMultipartUploadRequest.class);
        verify(s3Client).completeMultipartUpload(captor.capture());
        assertThat(captor.getValue().uploadId()).isEqualTo("up-1");
        assertThat(captor.getValue().multipartUpload().parts()).containsExactly(
                CompletedPart.builder().partNumber(1).eTag("e1").build(),
                CompletedPart.builder().partNumber(2).eTag("e2").build());
    }

    @Test
    void abortMultipartUploadTargetsUpload() {
        s3Service.abortMultipartUpload("key", "up-1");

        verify(s3Client).abortMultipartUpload(AbortMultipartUploadRequest.builder().bucket("bucket").key("key").uploadId("up-1").build());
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
