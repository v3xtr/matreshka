package com.matreshka.media_service.application.port;

public interface IS3Service {
    String generatePresignedPutUrl(String key);
    void deleteObject(String key);
    String publicUrl(String key);
}
