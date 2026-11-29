package com.matreshka.feed_service.internal.repo;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VideoCacheRepoTest {

    @Mock StringRedisTemplate redisTemplate;
    @Mock ValueOperations<String, String> valueOps;
    VideoCacheRepo repo;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOps);
        repo = new VideoCacheRepo(redisTemplate);
    }

    @Test
    void likeAndUnlikeAdjustCounter() {
        repo.like("v");
        repo.unlike("v");

        verify(valueOps).increment("likes:post:v");
        verify(valueOps).decrement("likes:post:v");
    }

    @Test
    void addViewIncrementsPerUserViewKey() {
        repo.addView("v", "u");

        verify(valueOps).increment("views:post:v:userIdu");
    }

    @Test
    void getDeltaParsesCounter() {
        when(valueOps.get("likes:post:v")).thenReturn("-4");

        assertThat(repo.getDelta("v")).isEqualTo(-4L);
    }

    @Test
    void getDeltaDefaultsToZeroForMissingOrCorruptValue() {
        when(valueOps.get("likes:post:a")).thenReturn(null);
        when(valueOps.get("likes:post:b")).thenReturn("oops");

        assertThat(repo.getDelta("a")).isZero();
        assertThat(repo.getDelta("b")).isZero();
    }

    @Test
    void hasViewedReadsSameKeyThatAddViewWrites() {
        when(redisTemplate.hasKey("views:post:v:userIdu")).thenReturn(true);

        assertThat(repo.hasViewed("v", "u")).isTrue();
        assertThat(repo.hasViewed("v", "other")).isFalse();
    }
}
