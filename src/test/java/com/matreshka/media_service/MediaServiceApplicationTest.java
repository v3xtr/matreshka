package com.matreshka.media_service;

import com.matreshka.media_service.internal.domain.MEDIA_TYPE;
import com.matreshka.media_service.internal.infrastructure.persistence.MediaEntity;
import com.matreshka.media_service.internal.infrastructure.persistence.UserEntity;
import com.matreshka.media_service.internal.repo.IMediaRepo;
import com.matreshka.media_service.internal.repo.IUserRepo;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.cloud.stream.binder.test.TestChannelBinderConfiguration;
import org.springframework.context.annotation.Import;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.cloud.stream.default-binder=integration",
        "aws.s3.region=us-east-1",
        "aws.s3.access-key=test",
        "aws.s3.secret-key=test",
        "aws.s3.endpoint=http://localhost:9000",
        "aws.s3.bucket.name=test-bucket",
        "jwt.access.token.secret=test-secret-test-secret-test-secret-32"
})
@Testcontainers(disabledWithoutDocker = true)
@Import(TestChannelBinderConfiguration.class)
class MediaServiceApplicationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private Flyway flyway;

    @Autowired
    private IUserRepo userRepo;

    @Autowired
    private IMediaRepo mediaRepo;

    @Test
    void migrationsBuildSchemaMatchingEntities() {
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("11");

        UserEntity user = userRepo.save(new UserEntity("u1", null));
        MediaEntity media = new MediaEntity();
        media.setFileName("f");
        media.setS3Key("u1/videos/a.mp4");
        media.setUrl("u");
        media.setType(MEDIA_TYPE.VIDEOS);
        media.setMimeType("video/mp4");
        media.setDescription("d");
        media.setAdvertId("ad");
        media.setUser(user);
        mediaRepo.save(media);

        assertThat(mediaRepo.findByS3Key("u1/videos/a.mp4")).get()
                .extracting(MediaEntity::getAdvertId).isEqualTo("ad");
    }
}
