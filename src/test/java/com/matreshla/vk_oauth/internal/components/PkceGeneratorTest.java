package com.matreshla.vk_oauth.internal.components;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

class PkceGeneratorTest {

    private final PkceGenerator generator = new PkceGenerator();

    @Test
    void challengeIsUrlSafeSha256OfVerifier() throws Exception {
        PkceGenerator.PkcePair pair = generator.generate();

        byte[] hash = MessageDigest.getInstance("SHA-256").digest(pair.verifier().getBytes(StandardCharsets.US_ASCII));

        assertThat(pair.challenge()).isEqualTo(Base64.getUrlEncoder().withoutPadding().encodeToString(hash));
        assertThat(pair.verifier()).matches("[A-Za-z0-9_-]{43,128}");
    }

    @Test
    void generatesDistinctVerifiers() {
        assertThat(generator.generate().verifier()).isNotEqualTo(generator.generate().verifier());
    }
}
