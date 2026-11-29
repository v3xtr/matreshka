package com.matreshka.feed_service.internal.infrastructure.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;

class JwtProviderTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-test-secret";
    private final JwtProvider provider = new JwtProvider(SECRET);

    private static String token(String secret, Date expiration) {
        return Jwts.builder()
                .claim("id", "user-1")
                .expiration(expiration)
                .signWith(Keys.hmacShaKeyFor(secret.getBytes()))
                .compact();
    }

    @Test
    void acceptsTokenSignedWithSameSecretAndExtractsUserId() {
        String token = token(SECRET, new Date(System.currentTimeMillis() + 60_000));

        assertThat(provider.isValidToken(token)).isTrue();
        assertThat(provider.extractUserId(token)).isEqualTo("user-1");
    }

    @Test
    void rejectsTokenSignedWithOtherSecret() {
        String token = token("another-secret-another-secret-another-secret", new Date(System.currentTimeMillis() + 60_000));

        assertThat(provider.isValidToken(token)).isFalse();
        assertThat(provider.extractUserId(token)).isNull();
    }

    @Test
    void rejectsExpiredAndMalformedTokens() {
        assertThat(provider.isValidToken(token(SECRET, new Date(System.currentTimeMillis() - 60_000)))).isFalse();
        assertThat(provider.isValidToken("garbage")).isFalse();
    }
}
