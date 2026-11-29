package com.matreshka.authservice.internal.components;

import com.matreshka.authservice.internal.configs.AuthProperties;
import com.matreshka.authservice.internal.exceptions.UnauthorizedException;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtBuilderTest {

    private final JwtBuilder jwtBuilder = new JwtBuilder(new AuthProperties(
            "access-secret-access-secret-access-secret",
            "refresh-secret-refresh-secret-refresh-secret"
    ));

    @Test
    void refreshTokenYieldsUserIdAndNewAccessToken() {
        Map<String, String> tokens = jwtBuilder.generateTokens("100");

        assertThat(jwtBuilder.extractUserIdFromRefresh(tokens.get("refreshToken"))).isEqualTo("100");
        assertThat(jwtBuilder.refreshAccessTokenByRefresh(tokens.get("refreshToken"))).isNotBlank();
    }

    @Test
    void accessTokenIsNotAcceptedAsRefreshToken() {
        String accessToken = jwtBuilder.generateTokens("100").get("accessToken");

        assertThat(jwtBuilder.extractUserIdFromRefresh(accessToken)).isNull();
        assertThatThrownBy(() -> jwtBuilder.refreshAccessTokenByRefresh(accessToken)).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void expiredRefreshTokenIsRejected() {
        String expired = jwtBuilder.createToken("100", "refresh-secret-refresh-secret-refresh-secret", -1000);

        assertThat(jwtBuilder.extractUserIdFromRefresh(expired)).isNull();
    }
}
