package com.matreshla.vk_oauth.internal.components;

import com.matreshla.vk_oauth.internal.configs.ApplicationJWTProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class JWTBuilderTest {

    private static final String ACCESS_SECRET = "a".repeat(64);
    private static final String REFRESH_SECRET = "r".repeat(64);

    private JWTBuilder jwtBuilder;

    @BeforeEach
    void setUp() {
        ApplicationJWTProperties properties = new ApplicationJWTProperties();
        properties.setAccessSecret(ACCESS_SECRET);
        properties.setRefreshSecret(REFRESH_SECRET);
        jwtBuilder = new JWTBuilder(properties);
    }

    @Test
    void generatesAccessAndRefreshTokensSignedWithTheirOwnSecrets() {
        Map<String, String> tokens = jwtBuilder.generateTokens("123");

        Claims access = parse(tokens.get("accessToken"), ACCESS_SECRET);
        Claims refresh = parse(tokens.get("refreshToken"), REFRESH_SECRET);

        assertThat(access.getSubject()).isEqualTo("123");
        assertThat(access.get("id", String.class)).isEqualTo("123");
        assertThat(refresh.getSubject()).isEqualTo("123");
        assertThat(refresh.get("id", String.class)).isEqualTo("123");
    }

    @Test
    void accessTokenExpiresInFifteenMinutesAndRefreshInSevenDays() {
        Map<String, String> tokens = jwtBuilder.generateTokens("123");
        Instant now = Instant.now();

        Instant accessExp = parse(tokens.get("accessToken"), ACCESS_SECRET).getExpiration().toInstant();
        Instant refreshExp = parse(tokens.get("refreshToken"), REFRESH_SECRET).getExpiration().toInstant();

        assertThat(accessExp).isCloseTo(now.plus(Duration.ofMinutes(15)), within(Duration.ofSeconds(30)));
        assertThat(refreshExp).isCloseTo(now.plus(Duration.ofDays(7)), within(Duration.ofSeconds(30)));
    }

    private Claims parse(String token, String secret) {
        return Jwts.parser()
                .verifyWith(Keys.hmacShaKeyFor(secret.getBytes()))
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
