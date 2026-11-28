package com.matreshka.thumbnail_service.application.port;

import java.io.IOException;
import java.nio.file.Path;

public interface IS3Service {
    Path downloadFile(String s3Key) throws IOException;
    String uploadFile(String s3Key, Path filePath);
}
