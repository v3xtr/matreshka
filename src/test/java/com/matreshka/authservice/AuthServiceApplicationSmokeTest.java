package com.matreshka.authservice;

import com.matreshka.authservice.internal.repo.UserRepository;
import com.matreshka.authservice.internal.repo.port.AuthCacheRepository;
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

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "spring.config.name=auth-service-smoke-test",
        "spring.application.name=auth-service",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.baseline-on-migrate=true",
        "spring.flyway.baseline-version=3",
        "spring.session.jdbc.initialize-schema=always",
        "spring.mail.host=localhost",
        "sms.ru.api-id=test-api-id",
        "verification.email.from=noreply@example.com",
        "jwt.secrets.access=test-access-secret-test-access-secret-test-access-secret-0000",
        "jwt.secrets.refresh=test-refresh-secret-test-refresh-secret-test-refresh-secret-00",
        "management.tracing.export.zipkin.enabled=false"
})
class AuthServiceApplicationSmokeTest {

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
    static void kafkaBinder(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.stream.kafka.binder.brokers", kafka::getBootstrapServers);
        registry.add("spring.cloud.stream.kafka.streams.binder.brokers", kafka::getBootstrapServers);
    }

    @Autowired
    private Flyway flyway;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuthCacheRepository authCacheRepository;

    @Test
    void contextStartsAgainstRealInfrastructure() {
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("4");
        assertThat(userRepository.findByEmailIgnoreCase("missing@example.com")).isEmpty();

        authCacheRepository.saveRefreshToken("smoke", "token");
        assertThat(authCacheRepository.findRefreshToken("smoke")).isEqualTo("token");
    }
}
