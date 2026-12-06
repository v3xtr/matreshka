package com.matreshka.media_service.application;

import com.matreshka.media_service.application.port.IS3Service;
import com.matreshka.media_service.delivery.http.dto.CompletedPartDTO;
import com.matreshka.media_service.internal.configs.S3Properties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.AbortMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompletedMultipartUpload;
import software.amazon.awssdk.services.s3.model.CompletedPart;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.UploadPartRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.UploadPartPresignRequest;

import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class S3Service implements IS3Service {

    private final S3Presigner s3Presigner;
    private final S3Client s3Client;
    private final S3Properties s3Properties;

    @Override
    public String createMultipartUpload(String key, String contentType) {
        return s3Client.createMultipartUpload(CreateMultipartUploadRequest.builder()
                        .bucket(s3Properties.bucket().name())
                        .key(key)
                        .contentType(contentType)
                        .build())
                .uploadId();
    }

    @Override
    public String presignUploadPart(String key, String uploadId, int partNumber) {
        UploadPartRequest uploadPartRequest = UploadPartRequest.builder()
                .bucket(s3Properties.bucket().name())
                .key(key)
                .uploadId(uploadId)
                .partNumber(partNumber)
                .build();

        return s3Presigner.presignUploadPart(UploadPartPresignRequest.builder()
                        .signatureDuration(s3Properties.presignUrlTtl())
                        .uploadPartRequest(uploadPartRequest)
                        .build())
                .url()
                .toString();
    }

    @Override
    public void completeMultipartUpload(String key, String uploadId, List<CompletedPartDTO> parts) {
        List<CompletedPart> completedParts = parts.stream()
                .sorted(Comparator.comparingInt(CompletedPartDTO::partNumber))
                .map(part -> CompletedPart.builder()
                        .partNumber(part.partNumber())
                        .eTag(part.eTag())
                        .build())
                .toList();

        s3Client.completeMultipartUpload(CompleteMultipartUploadRequest.builder()
                .bucket(s3Properties.bucket().name())
                .key(key)
                .uploadId(uploadId)
                .multipartUpload(CompletedMultipartUpload.builder().parts(completedParts).build())
                .build());
    }

    @Override
    public void abortMultipartUpload(String key, String uploadId) {
        s3Client.abortMultipartUpload(AbortMultipartUploadRequest.builder()
                .bucket(s3Properties.bucket().name())
                .key(key)
                .uploadId(uploadId)
                .build());
    }

    @Override
    public void deleteObject(String key) {
        DeleteObjectRequest deleteObjectRequest = DeleteObjectRequest.builder()
                .bucket(s3Properties.bucket().name())
                .key(key)
                .build();

        s3Client.deleteObject(deleteObjectRequest);
    }

    @Override
    public String publicUrl(String key) {
        return s3Properties.publicUrl().replaceAll("/+$", "") + "/" + key;
    }
}
