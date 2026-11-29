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
    void syncLikesFlushesNegativeDeltaAndDropsDrainedKey() {
        String key = "likes:post:" + videoId;
        when(redisTemplate.keys("likes:post:*")).thenReturn(Set.of(key));
        when(valueOps.getAndSet(key, "0")).thenReturn("-2");
        when(valueOps.get(key)).thenReturn("0");

        scheduler.syncLikesToDb();

        verify(videoRepo).incrementLikes(videoId, -2L);
        verify(redisTemplate).delete(key);
    }

    @Test
    void syncLikesKeepsKeyWhenNewLikesArrivedDuringFlush() {
        String key = "likes:post:" + videoId;
        when(redisTemplate.keys("likes:post:*")).thenReturn(Set.of(key));
        when(valueOps.getAndSet(key, "0")).thenReturn("3");
        when(valueOps.get(key)).thenReturn("1");

        scheduler.syncLikesToDb();

        verify(videoRepo).incrementLikes(videoId, 3L);
        verify(redisTemplate, never()).delete(key);
    }

    @Test
    void syncLikesSkipsKeysWithInvalidVideoId() {
        when(redisTemplate.keys("likes:post:*")).thenReturn(Set.of("likes:post:garbage"));
        when(valueOps.getAndSet("likes:post:garbage", "0")).thenReturn("5");

        scheduler.syncLikesToDb();

        verify(videoRepo, never()).incrementLikes(any(), anyLong());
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
    void syncDoesNothingWithoutKeys() {
        when(redisTemplate.keys("likes:post:*")).thenReturn(Set.of());

        scheduler.syncLikesToDb();

        verifyNoInteractions(videoRepo, valueOps);
    }
}
