package com.matreshka.authservice.internal.repo;

import com.matreshka.authservice.application.model.VerificationType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RedisAuthCacheRepositoryTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @InjectMocks
    private RedisAuthCacheRepository repository;

    @Test
    void incrementCounterRunsAtomicScriptWithTtlInMillis() {
        when(redisTemplate.execute(RedisAuthCacheRepository.INCREMENT_COUNTER_SCRIPT, List.of("sendLimit:EMAIL:a@b.c"), "600000"))
                .thenReturn(2L);

        assertThat(repository.incrementCounter("sendLimit:EMAIL:a@b.c", Duration.ofMinutes(10))).isEqualTo(2);
        verifyNoMoreInteractions(redisTemplate);
    }

    @Test
    void incrementCounterScriptSetsExpiryOnlyForFirstIncrement() {
        String script = RedisAuthCacheRepository.INCREMENT_COUNTER_SCRIPT.getScriptAsString();

        assertThat(script).contains("redis.call('INCR', KEYS[1])", "if counter == 1 then", "redis.call('PEXPIRE', KEYS[1], ARGV[1])");
        assertThat(RedisAuthCacheRepository.INCREMENT_COUNTER_SCRIPT.getResultType()).isEqualTo(Long.class);
    }

    @Test
    void consumeVerificationCodeReturnsTrueWhenScriptDeletedKey() {
        when(redisTemplate.execute(RedisAuthCacheRepository.CONSUME_CODE_SCRIPT, List.of("SMS:+79991234567"), "123456"))
                .thenReturn(1L);

        assertThat(repository.consumeVerificationCode("+79991234567", "123456", VerificationType.SMS)).isTrue();
    }

    @Test
    void consumeVerificationCodeReturnsFalseOnMismatch() {
        when(redisTemplate.execute(RedisAuthCacheRepository.CONSUME_CODE_SCRIPT, List.of("EMAIL:a@b.c"), "000000"))
                .thenReturn(0L);

        assertThat(repository.consumeVerificationCode("a@b.c", "000000", VerificationType.EMAIL)).isFalse();
    }

    @Test
    void consumeScriptComparesAndDeletesInOneCall() {
        assertThat(RedisAuthCacheRepository.CONSUME_CODE_SCRIPT.getScriptAsString())
                .contains("redis.call('GET', KEYS[1]) == ARGV[1]", "redis.call('DEL', KEYS[1])");
    }

    @Test
    void saveVerificationCodeUsesTypedKeyAndTtl() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        repository.saveVerificationCode("a@b.c", "123456", VerificationType.EMAIL);

        verify(valueOperations).set("EMAIL:a@b.c", "123456", Duration.ofMinutes(5));
    }

    @Test
    void refreshTokenIsStoredAndReadByUserKey() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("refreshToken:42")).thenReturn("token");

        repository.saveRefreshToken("42", "token");

        verify(valueOperations).set("refreshToken:42", "token", Duration.ofDays(7));
        assertThat(repository.findRefreshToken("42")).isEqualTo("token");
    }

    @Test
    void saveRefreshTokenRejectsNull() {
        assertThatThrownBy(() -> repository.saveRefreshToken("42", null)).isInstanceOf(RuntimeException.class);
    }
}
