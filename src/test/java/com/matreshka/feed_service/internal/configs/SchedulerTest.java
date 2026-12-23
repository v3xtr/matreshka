package com.matreshka.feed_service.internal.configs;

import com.matreshka.feed_service.internal.repo.IVideoRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SchedulerTest {

    @Mock StringRedisTemplate redisTemplate;
    @Mock ValueOperations<String, String> valueOps;
    @Mock IVideoRepo videoRepo;
    @InjectMocks Scheduler scheduler;

    private final UUID videoId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOps);
    }

    @Test
    void syncViewsIncrementsPositiveDeltaFromPerUserKey() {
        String key = "views:post:" + videoId + ":userIdu";
        when(redisTemplate.keys("views:post:*")).thenReturn(Set.of(key));
        when(valueOps.getAndSet(key, "0")).thenReturn("1");

        scheduler.syncViewsToDb();

        verify(videoRepo).incrementViews(videoId, 1L);
    }

    @Test
    void syncViewsDeletesKeyWithoutPositiveDelta() {
        String key = "views:post:" + videoId + ":userIdu";
        when(redisTemplate.keys("views:post:*")).thenReturn(Set.of(key));
        when(valueOps.getAndSet(key, "0")).thenReturn("0");

        scheduler.syncViewsToDb();

        verify(videoRepo, never()).incrementViews(any(), anyLong());
        verify(redisTemplate).delete(key);
    }

    @Test
    void syncViewsReturnsDeltaToRedisWhenDatabaseUpdateFails() {
        String key = "views:post:" + videoId + ":userIdu";
        when(redisTemplate.keys("views:post:*")).thenReturn(Set.of(key));
        when(valueOps.getAndSet(key, "0")).thenReturn("3");
        doThrow(new IllegalStateException("db down")).when(videoRepo).incrementViews(videoId, 3L);

        scheduler.syncViewsToDb();

        verify(valueOps).increment(key, 3L);
        verify(redisTemplate, never()).delete(key);
    }

    @Test
    void syncDoesNothingWithoutKeys() {
        when(redisTemplate.keys("views:post:*")).thenReturn(Set.of());

        scheduler.syncViewsToDb();

        verifyNoInteractions(videoRepo, valueOps);
    }
}
