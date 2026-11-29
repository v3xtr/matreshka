package com.matreshka.notification_service.internal.infrastructure.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;

class JwtProviderTest {

    private static final String SECRET = "test-secret-key-that-is-long-enough-for-hs256";

    private final JwtProvider jwtProvider = new JwtProvider(SECRET);

    @Test
    void acceptsTokenSignedWithServiceKeyAndExtractsUserId() {
        String token = token(SECRET, Instant.now().plusSeconds(60));

        assertThat(jwtProvider.isValidToken(token)).isTrue();
        assertThat(jwtProvider.extractUserId(token)).isEqualTo("u1");
    }

    @Test
    void rejectsTokenSignedWithForeignKey() {
        String token = token("another-secret-key-that-is-long-enough-hs256", Instant.now().plusSeconds(60));

        assertThat(jwtProvider.isValidToken(token)).isFalse();
        assertThat(jwtProvider.extractUserId(token)).isNull();
    }

    @Test
    void rejectsExpiredToken() {
        assertThat(jwtProvider.isValidToken(token(SECRET, Instant.now().minusSeconds(60)))).isFalse();
    }

    @Test
    void rejectsGarbage() {
        assertThat(jwtProvider.isValidToken("not-a-jwt")).isFalse();
    }

    private static String token(String secret, Instant expiresAt) {
        return Jwts.builder()
                .claim("id", "u1")
                .expiration(Date.from(expiresAt))
                .signWith(Keys.hmacShaKeyFor(secret.getBytes()))
                .compact();
    }
}
