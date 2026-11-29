package com.matreshka.notification_service.internal.repo.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.matreshka.notification_service.internal.models.ChatNotificationEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationCacheRepoTest {

    private static final String QUEUE = "notifications_queue";

    @Mock
    private RedisTemplate<String, String> redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOps;
    @Mock
    private ListOperations<String, String> listOps;

    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private NotificationCacheRepo cacheRepo;

    @BeforeEach
    void setUp() {
        cacheRepo = new NotificationCacheRepo(redisTemplate, objectMapper);
    }

    @Test
    void saveToCacheStoresJsonUnderReceiver() throws Exception {
        ChatNotificationEvent event = event("hi");
        when(redisTemplate.opsForValue()).thenReturn(valueOps);

        cacheRepo.saveToCache(event);

        verify(valueOps).set("u1", objectMapper.writeValueAsString(event));
    }

    @Test
    void popAllReturnsEmptyForEmptyQueue() {
        when(redisTemplate.opsForList()).thenReturn(listOps);
        when(listOps.size(QUEUE)).thenReturn(0L);

        assertThat(cacheRepo.popAll()).isEmpty();
        verify(listOps, never()).trim(anyString(), anyLong(), anyLong());
    }

    @Test
    void popAllDrainsQueueAndSkipsCorruptEntries() throws Exception {
        ChatNotificationEvent first = event("one");
        ChatNotificationEvent second = event("two");
        when(redisTemplate.opsForList()).thenReturn(listOps);
        when(listOps.size(QUEUE)).thenReturn(3L);
        when(listOps.range(QUEUE, 0, 2)).thenReturn(List.of(
                objectMapper.writeValueAsString(first), "not-json", objectMapper.writeValueAsString(second)));

        assertThat(cacheRepo.popAll()).containsExactly(first, second);
        verify(listOps).trim(QUEUE, 3, -1);
    }

    private static ChatNotificationEvent event(String message) {
        return new ChatNotificationEvent("1", "u2", "u1", "r", message, false, LocalDateTime.of(2026, 1, 1, 0, 0));
    }
}
