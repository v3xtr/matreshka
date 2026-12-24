package com.matreshka.chat_service;

import com.matreshka.chat_service.delivery.socket.ChatSocket;
import com.matreshka.chat_service.internal.components.RoomSubscriptionRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "jwt.secrets.access=test-secret-test-secret-test-secret-0123456789")
@Testcontainers(disabledWithoutDocker = true)
class ChatServiceApplicationSmokeTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Container
    static MongoDBContainer mongo = new MongoDBContainer("mongo:7");

    @Container
    @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka-native:3.8.0");

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", mongo::getReplicaSetUrl);
        registry.add("spring.cloud.stream.kafka.binder.brokers", kafka::getBootstrapServers);
    }

    @Autowired
    private ApplicationContext context;

    @Test
    void contextStartsAgainstRealInfrastructure() {
        assertThat(context.getBean(ChatSocket.class)).isNotNull();
    }

    @Autowired
    private RoomSubscriptionRegistry subscriptionRegistry;

    @Test
    void roomPresenceIsStoredInRedis() {
        subscriptionRegistry.subscribe("smoke-session", "sub-1", "smoke-room", "smoke-user");

        assertThat(subscriptionRegistry.isUserSubscribedToRoom("smoke-room", "smoke-user")).isTrue();

        subscriptionRegistry.unsubscribeSession("smoke-session");

        assertThat(subscriptionRegistry.isUserSubscribedToRoom("smoke-room", "smoke-user")).isFalse();
    }
}
