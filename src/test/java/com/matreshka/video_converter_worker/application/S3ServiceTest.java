package com.matreshka.video_converter_worker.application;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.AbortableInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class S3ServiceTest {

    private static final String BUCKET = "videos";

    @Mock
    private S3Client s3Client;

    private S3Service s3Service;

    @BeforeEach
    void setUp() {
        s3Service = new S3Service(s3Client);
        ReflectionTestUtils.setField(s3Service, "bucketName", BUCKET);
        ReflectionTestUtils.setField(s3Service, "publicBaseUrl", "https://s3.example.com/" + BUCKET + "/");
    }

    @Test
    void downloadsObjectIntoTempFile() throws Exception {
        byte[] content = "video-bytes".getBytes();
        when(s3Client.getObject(any(GetObjectRequest.class))).thenReturn(new ResponseInputStream<>(
                GetObjectResponse.builder().build(),
                AbortableInputStream.create(new ByteArrayInputStream(content))));

        File file = s3Service.download("raw/video.mp4");

        try {
            ArgumentCaptor<GetObjectRequest> request = ArgumentCaptor.forClass(GetObjectRequest.class);
            verify(s3Client).getObject(request.capture());
            assertThat(request.getValue().bucket()).isEqualTo(BUCKET);
            assertThat(request.getValue().key()).isEqualTo("raw/video.mp4");
            assertThat(file.getName()).startsWith("input_").endsWith(".mp4");
            assertThat(Files.readAllBytes(file.toPath())).isEqualTo(content);
        } finally {
            Files.deleteIfExists(file.toPath());
        }
    }

    @Test
    void resolvesBucketNameFromApplicationProperty(@TempDir Path dir) throws Exception {
        File file = Files.writeString(dir.resolve("output.mp4"), "converted").toFile();

        new ApplicationContextRunner()
                .withPropertyValues("aws.s3.bucket-name=" + BUCKET, "aws.s3.public-url=https://s3.example.com/" + BUCKET)
                .withBean(S3Client.class, () -> s3Client)
                .withBean(S3Service.class)
                .run(context -> context.getBean(S3Service.class).upload(file, "user-1"));

        ArgumentCaptor<PutObjectRequest> request = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(request.capture(), any(RequestBody.class));
        assertThat(request.getValue().bucket()).isEqualTo(BUCKET);
    }

    @Test
    void propagatesS3ErrorsOnDownload() {
        when(s3Client.getObject(any(GetObjectRequest.class)))
                .thenThrow(NoSuchKeyException.builder().message("missing").build());

        assertThatThrownBy(() -> s3Service.download("raw/missing.mp4"))
                .isInstanceOf(NoSuchKeyException.class);
    }

    @Test
    void uploadsIntoOwnersVideoFolderAndDeletesLocalFile(@TempDir Path dir) throws Exception {
        File file = Files.writeString(dir.resolve("output.mp4"), "converted").toFile();

        String key = s3Service.upload(file, "user-1");

        ArgumentCaptor<PutObjectRequest> request = ArgumentCaptor.forClass(PutObjectRequest.class);
        ArgumentCaptor<RequestBody> body = ArgumentCaptor.forClass(RequestBody.class);
        verify(s3Client).putObject(request.capture(), body.capture());
        assertThat(request.getValue().bucket()).isEqualTo(BUCKET);
        assertThat(request.getValue().key()).isEqualTo(key);
        assertThat(key).matches("user-1/videos/[0-9a-f-]{36}\\.mp4");
        assertThat(body.getValue().optionalContentLength()).contains((long) "converted".length());
        assertThat(file).doesNotExist();
    }

    @Test
    void generatesUniqueKeysPerUpload(@TempDir Path dir) throws Exception {
        File first = Files.writeString(dir.resolve("a.mp4"), "a").toFile();
        File second = Files.writeString(dir.resolve("b.mp4"), "b").toFile();

        assertThat(s3Service.upload(first, "user-1")).isNotEqualTo(s3Service.upload(second, "user-1"));
    }

    @Test
    void buildsPathStylePublicUrlForKey() {
        assertThat(s3Service.publicUrl("processed/1.mp4"))
                .isEqualTo("https://s3.example.com/" + BUCKET + "/processed/1.mp4");
    }
}
