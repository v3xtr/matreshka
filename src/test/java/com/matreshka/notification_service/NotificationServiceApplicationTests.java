package com.matreshka.notification_service;

import com.google.firebase.FirebaseApp;
import com.matreshka.notification_service.application.port.INotificationService;
import com.matreshka.notification_service.delivery.http.dto.NotificationResponseDTO;
import com.matreshka.notification_service.internal.infrastructure.persistence.persistence.PushTokenEntity;
import com.matreshka.notification_service.internal.models.AuthNotificationEvent;
import com.matreshka.notification_service.internal.models.ChatNotificationEvent;
import com.matreshka.notification_service.internal.repo.INotificationRepo;
import com.matreshka.notification_service.internal.repo.IPushTokenRepo;
import com.matreshka.notification_service.delivery.http.dto.NotificationRequestDTO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class NotificationServiceApplicationTests {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Container
    static KafkaContainer kafka = new KafkaContainer("apache/kafka:3.8.0");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        registry.add("spring.cloud.stream.kafka.binder.brokers", kafka::getBootstrapServers);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    @MockitoBean
    private FirebaseApp firebaseApp;

    @Autowired
    private INotificationRepo notificationRepo;

    @Autowired
    private IPushTokenRepo pushTokenRepo;

    @Autowired
    private INotificationService notificationService;

    @Test
    void contextLoadsAgainstMigratedSchema() {
        pushTokenRepo.save(PushTokenEntity.builder().userId("u1").token("tok").build());

        assertThat(pushTokenRepo.findByUserId("u1")).map(PushTokenEntity::getToken).contains("tok");
        assertThat(notificationRepo.findAllByUserId("u1")).isEmpty();
    }

    @Test
    void saveTokenReplacesTokenOfSameUser() {
        notificationService.saveToken("token-user", new NotificationRequestDTO("first"));
        notificationService.saveToken("token-user", new NotificationRequestDTO("second"));

        assertThat(pushTokenRepo.findByUserId("token-user")).map(PushTokenEntity::getToken).contains("second");
    }

    @Test
    void notificationsArePersistedWithTitleAndSender() {
        notificationService.saveNotification(new ChatNotificationEvent("1", "u2", "u3", "r", "hi", false, LocalDateTime.now()));
        notificationService.saveNotification(new AuthNotificationEvent("2", "u3", "welcome", LocalDateTime.now(), null));

        assertThat(notificationRepo.findAllByUserId("u3"))
                .extracting(entity -> entity.getTitle() + "|" + entity.getFromUserId())
                .containsExactlyInAnyOrder("Новое сообщение от u2|u2", AuthNotificationEvent.SYSTEM_TITLE + "|system");
        assertThat(notificationService.getNotifications("u3"))
                .extracting(NotificationResponseDTO::createdAt)
                .doesNotContainNull();
    }
}
