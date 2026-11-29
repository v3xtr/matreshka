package com.matreshka.profile_service.internal.infrastructure.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JwtProviderTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-0123456789";

    private final JwtProvider jwtProvider = new JwtProvider(SECRET);

    @Test
    void acceptsTokenSignedWithConfiguredSecretAndExtractsId() {
        String token = token(SECRET);

        assertThat(jwtProvider.isValidToken(token)).isTrue();
        assertThat(jwtProvider.extractUserId(token)).isEqualTo("u1");
    }

    @Test
    void rejectsTokenSignedWithOtherSecret() {
        String token = token("other-secret-other-secret-other-secret-012345");

        assertThat(jwtProvider.isValidToken(token)).isFalse();
        assertThat(jwtProvider.extractUserId(token)).isNull();
    }

    @Test
    void rejectsGarbage() {
        assertThat(jwtProvider.isValidToken("not-a-jwt")).isFalse();
    }

    private static String token(String secret) {
        return Jwts.builder().claim("id", "u1").signWith(Keys.hmacShaKeyFor(secret.getBytes())).compact();
    }
}
