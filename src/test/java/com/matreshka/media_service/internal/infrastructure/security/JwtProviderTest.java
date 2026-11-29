package com.matreshka.media_service.internal.infrastructure.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;

class JwtProviderTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-test-secret-0123456789";

    private final JwtProvider jwtProvider = new JwtProvider(SECRET);

    @Test
    void validTokenYieldsUserId() {
        String token = token(SECRET, Instant.now().plusSeconds(300));

        assertThat(jwtProvider.isValidToken(token)).isTrue();
        assertThat(jwtProvider.extractUserId(token)).isEqualTo("u1");
    }

    @Test
    void expiredTokenIsRejected() {
        String token = token(SECRET, Instant.now().minusSeconds(600));

        assertThat(jwtProvider.isValidToken(token)).isFalse();
        assertThat(jwtProvider.extractUserId(token)).isNull();
    }

    @Test
    void tokenSignedWithOtherKeyIsRejected() {
        String token = token("other-secret-other-secret-other-secret-other-secret-012345", Instant.now().plusSeconds(300));

        assertThat(jwtProvider.isValidToken(token)).isFalse();
    }

    @Test
    void garbageIsRejected() {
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
