package com.matreshla.vk_oauth;

import com.matreshla.vk_oauth.internal.repo.IUserRepo;
import com.matreshla.vk_oauth.internal.repo.port.ITokenCacheRepo;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "management.tracing.export.zipkin.enabled=false",
        "jwt.access-secret=test-access-secret-test-access-secret-test-access-secret-0000",
        "jwt.refresh-secret=test-refresh-secret-test-refresh-secret-test-refresh-secret-00",
        "vk.oauth.client-secret=test-client-secret"
})
class VkOauthApplicationSmokeTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Container
    @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka-native:3.8.0");

    @Container
    @ServiceConnection
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void infrastructure(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.cloud.stream.kafka.binder.brokers", kafka::getBootstrapServers);
    }

    @Autowired
    private Flyway flyway;

    @Autowired
    private IUserRepo userRepo;

    @Autowired
    private ITokenCacheRepo tokenCacheRepo;

    @Test
    void contextStartsAgainstRealInfrastructure() {
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("9");
        assertThat(userRepo.findByVkId("missing")).isEmpty();

        tokenCacheRepo.save("smoke", "token", Duration.ofMinutes(1));
        assertThat(tokenCacheRepo.getAndRemove("smoke")).contains("token");
    }
}
