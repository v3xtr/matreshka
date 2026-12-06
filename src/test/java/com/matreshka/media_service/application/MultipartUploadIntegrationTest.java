package com.matreshka.media_service.application;

import com.matreshka.media_service.delivery.http.dto.CompletedPartDTO;
import com.matreshka.media_service.delivery.http.dto.UploadAbortRequestDTO;
import com.matreshka.media_service.delivery.http.dto.UploadCompleteRequestDTO;
import com.matreshka.media_service.delivery.http.dto.UploadInitRequestDTO;
import com.matreshka.media_service.delivery.http.dto.UploadInitResponseDTO;
import com.matreshka.media_service.delivery.http.dto.UploadPartUrlDTO;
import com.matreshka.media_service.internal.adapter.Bucket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.ListMultipartUploadsRequest;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
class MultipartUploadIntegrationTest {

    private static final String BUCKET = "media";
    private static final long PART_SIZE = 5L * 1024 * 1024;

    @Container
    private static final GenericContainer<?> MINIO = new GenericContainer<>("minio/minio:latest")
            .withCommand("server", "/data")
            .withEnv("MINIO_ROOT_USER", "test-access")
            .withEnv("MINIO_ROOT_PASSWORD", "test-secret-key")
            .withExposedPorts(9000)
            .waitingFor(Wait.forHttp("/minio/health/ready").forPort(9000));

    private static S3Client s3Client;
    private static MediaService mediaService;
    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeAll
    static void setUp() {
        String endpoint = "http://" + MINIO.getHost() + ":" + MINIO.getMappedPort(9000);
        Bucket bucket = new Bucket(endpoint, "us-east-1", "test-access", "test-secret-key");
        s3Client = bucket.s3Client();
        s3Client.createBucket(b -> b.bucket(BUCKET));

        S3Service s3Service = new S3Service(bucket.s3Presigner(), s3Client);
        ReflectionTestUtils.setField(s3Service, "bucketName", BUCKET);
        ReflectionTestUtils.setField(s3Service, "publicBaseUrl", endpoint + "/" + BUCKET);
        ReflectionTestUtils.setField(s3Service, "urlTtl", Duration.ofMinutes(15));

        mediaService = new MediaService(s3Service, null, null, null);
        ReflectionTestUtils.setField(mediaService, "partSize", PART_SIZE);
        ReflectionTestUtils.setField(mediaService, "maxSize", 100L * 1024 * 1024);
    }

    @Test
    void uploadsFileInPartsThroughPresignedUrls() throws Exception {
        byte[] file = new byte[(int) (PART_SIZE * 2 + 123_456)];
        ThreadLocalRandom.current().nextBytes(file);

        UploadInitResponseDTO init = mediaService.initiateUpload("u1", new UploadInitRequestDTO("clip.mp4", "video/mp4", file.length));
        assertThat(init.parts()).hasSize(3);

        List<CompletedPartDTO> completed = new ArrayList<>();
        for (UploadPartUrlDTO part : init.parts().reversed()) {
            int from = (int) ((part.partNumber() - 1) * init.partSize());
            int to = (int) Math.min(file.length, from + init.partSize());
            HttpResponse<Void> response = http.send(
                    HttpRequest.newBuilder(URI.create(part.url()))
                            .PUT(HttpRequest.BodyPublishers.ofByteArray(Arrays.copyOfRange(file, from, to)))
                            .build(),
                    HttpResponse.BodyHandlers.discarding());
            assertThat(response.statusCode()).isEqualTo(200);
            completed.add(new CompletedPartDTO(part.partNumber(), response.headers().firstValue("ETag").orElseThrow()));
        }

        mediaService.completeUpload("u1", new UploadCompleteRequestDTO(init.s3Key(), init.uploadId(), completed));

        ResponseBytes<GetObjectResponse> stored = s3Client.getObjectAsBytes(b -> b.bucket(BUCKET).key(init.s3Key()));
        assertThat(stored.asByteArray()).isEqualTo(file);
        assertThat(stored.response().contentType()).isEqualTo("video/mp4");
        assertThat(init.s3Key()).startsWith("u1/videos/").endsWith(".mp4");
    }

    @Test
    void abortDiscardsUnfinishedUpload() throws Exception {
        UploadInitResponseDTO init = mediaService.initiateUpload("u1", new UploadInitRequestDTO("clip.mp4", "video/mp4", 1024));

        mediaService.abortUpload("u1", new UploadAbortRequestDTO(init.s3Key(), init.uploadId()));

        assertThat(s3Client.listMultipartUploads(ListMultipartUploadsRequest.builder().bucket(BUCKET).build()).uploads())
                .noneMatch(upload -> upload.uploadId().equals(init.uploadId()));
    }
}
