package com.matreshka.authservice.internal.components;

import org.junit.jupiter.api.RepeatedTest;

import static org.assertj.core.api.Assertions.assertThat;

class GeneratorsTest {

    @RepeatedTest(20)
    void verificationCodeIsSixDigits() {
        assertThat(new VerificationCodeGenerator().generateCode()).matches("\\d{6}");
    }

    @RepeatedTest(20)
    void idIsTwelveDigits() {
        assertThat(new IdGenerator().generateId()).matches("\\d{12}");
    }
}
