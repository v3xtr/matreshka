package com.matreshka.media_service.application.port;

import com.matreshka.media_service.delivery.http.dto.CompletedPartDTO;

import java.util.List;

public interface IS3Service {
    String createMultipartUpload(String key, String contentType);
    String presignUploadPart(String key, String uploadId, int partNumber);
    void completeMultipartUpload(String key, String uploadId, List<CompletedPartDTO> parts);
    void abortMultipartUpload(String key, String uploadId);
    void deleteObject(String key);
    String publicUrl(String key);
}
