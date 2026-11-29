package com.matreshka.chat_service.internal.infrastructure.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;

class JwtProviderTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-test-secret-test-secret-1234";

    private final JwtProvider jwtProvider = new JwtProvider(SECRET);

    private static String token(String secret, Date expiration) {
        return Jwts.builder()
                .claim("id", "u1")
                .expiration(expiration)
                .signWith(Keys.hmacShaKeyFor(secret.getBytes()))
                .compact();
    }

    @Test
    void validTokenIsAcceptedAndUserIdExtracted() {
        String token = token(SECRET, new Date(System.currentTimeMillis() + 60_000));

        assertThat(jwtProvider.isValidToken(token)).isTrue();
        assertThat(jwtProvider.extractUserId(token)).isEqualTo("u1");
    }

    @Test
    void tokenSignedWithOtherKeyIsRejected() {
        String token = token(SECRET.replace('1', '9'), new Date(System.currentTimeMillis() + 60_000));

        assertThat(jwtProvider.isValidToken(token)).isFalse();
        assertThat(jwtProvider.extractUserId(token)).isNull();
    }

    @Test
    void expiredTokenIsRejected() {
        assertThat(jwtProvider.isValidToken(token(SECRET, new Date(System.currentTimeMillis() - 60_000)))).isFalse();
    }

    @Test
    void malformedTokenIsRejected() {
        assertThat(jwtProvider.isValidToken("garbage")).isFalse();
        assertThat(jwtProvider.extractUserId("garbage")).isNull();
    }
}
