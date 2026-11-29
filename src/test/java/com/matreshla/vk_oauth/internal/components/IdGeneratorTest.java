package com.matreshla.vk_oauth.internal.components;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IdGeneratorTest {

    @Test
    void generatesTwelveDigitId() {
        assertThat(new IdGenerator().generateId()).matches("\\d{12}");
    }
}
