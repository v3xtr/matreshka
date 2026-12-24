package com.matreshka.chat_service.internal.repo;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
class RedisRoomPresenceRepoTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    private static LettuceConnectionFactory connectionFactory;
    private static StringRedisTemplate redisTemplate;
    private static RedisRoomPresenceRepo repo;

    @BeforeAll
    static void connect() {
        connectionFactory = new LettuceConnectionFactory(redis.getHost(), redis.getMappedPort(6379));
        connectionFactory.afterPropertiesSet();
        redisTemplate = new StringRedisTemplate(connectionFactory);
        redisTemplate.afterPropertiesSet();
        repo = new RedisRoomPresenceRepo(redisTemplate);
    }

    @AfterAll
    static void disconnect() {
        connectionFactory.destroy();
    }

    @Test
    void addedSubscriptionIsPresentUntilRemoved() {
        Instant now = Instant.now();
        repo.add("room-a", "u1", "pod-1/s1/sub-1", now.plusSeconds(60));

        assertThat(repo.isPresent("room-a", "u1", now)).isTrue();
        assertThat(repo.isPresent("room-a", "u2", now)).isFalse();

        repo.remove("room-a", "u1", "pod-1/s1/sub-1");

        assertThat(repo.isPresent("room-a", "u1", now)).isFalse();
    }

    @Test
    void userStaysPresentWhileAnySubscriptionIsAlive() {
        Instant now = Instant.now();
        repo.add("room-b", "u1", "pod-1/s1/sub-1", now.plusSeconds(60));
        repo.add("room-b", "u1", "pod-2/s7/sub-1", now.plusSeconds(60));

        repo.remove("room-b", "u1", "pod-1/s1/sub-1");

        assertThat(repo.isPresent("room-b", "u1", now)).isTrue();
    }

    @Test
    void subscriptionOfDeadPodExpires() {
        Instant now = Instant.now();
        repo.add("room-c", "u1", "dead-pod/s1/sub-1", now.plusSeconds(60));

        assertThat(repo.isPresent("room-c", "u1", now.plus(Duration.ofSeconds(61)))).isFalse();
        assertThat(redisTemplate.getExpire("chat:presence:room-c:u1")).isBetween(1L, 60L);
    }
}
