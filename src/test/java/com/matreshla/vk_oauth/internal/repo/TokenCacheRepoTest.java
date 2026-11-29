package com.matreshla.vk_oauth.internal.repo;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TokenCacheRepoTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private TokenCacheRepo repo;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        repo = new TokenCacheRepo(redisTemplate);
    }

    @Test
    void savesTokenWithoutTtl() {
        repo.saveToken("user", "token");

        verify(valueOperations).set("user", "token");
    }

    @Test
    void savesValueWithTtl() {
        repo.save("key", "value", Duration.ofMinutes(5));

        verify(valueOperations).set("key", "value", Duration.ofMinutes(5));
    }

    @Test
    void getAndRemoveReturnsValueAndDeletesKey() {
        when(valueOperations.get("key")).thenReturn("value");

        assertThat(repo.getAndRemove("key")).contains("value");
        verify(redisTemplate).delete("key");
    }

    @Test
    void getAndRemoveReturnsEmptyWhenMissing() {
        assertThat(repo.getAndRemove("key")).isEmpty();
        verify(redisTemplate, never()).delete(anyString());
    }
}
