package com.matreshka.authservice.application.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VerificationTypeTest {

    @Test
    void emailIsTrimmedAndLowercased() {
        assertThat(VerificationType.EMAIL.normalize("  User@Mail.RU ")).isEqualTo("user@mail.ru");
        assertThat(VerificationType.EMAIL.lookupVariants("user@mail.ru")).containsExactly("user@mail.ru");
    }

    @ParameterizedTest
    @CsvSource({
            "'+7 (999) 123-45-67', +79991234567",
            "89991234567, +79991234567",
            "9991234567, +79991234567",
            "79991234567, +79991234567",
            "+44 20 7946 0958, +442079460958"
    })
    void phoneIsNormalizedToE164(String input, String expected) {
        assertThat(VerificationType.SMS.normalize(input)).isEqualTo(expected);
    }

    @Test
    void russianPhoneLookupCoversLegacyFormats() {
        assertThat(VerificationType.SMS.lookupVariants("+79991234567"))
                .containsExactly("+79991234567", "79991234567", "89991234567", "9991234567");
    }

    @Test
    void foreignPhoneLookupCoversPlusAndDigits() {
        assertThat(VerificationType.SMS.lookupVariants("+442079460958")).containsExactly("+442079460958", "442079460958");
    }

    @ParameterizedTest
    @CsvSource({"' email ', EMAIL", "Sms, SMS"})
    void fromStringIsCaseInsensitive(String value, VerificationType expected) {
        assertThat(VerificationType.fromString(value)).isEqualTo(expected);
    }

    @Test
    void fromStringRejectsUnknownType() {
        assertThatThrownBy(() -> VerificationType.fromString("push")).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @CsvSource({"+79991234567, SMS", "' 89991234567 ', SMS", "user@mail.ru, EMAIL", "user123, EMAIL"})
    void loginTypeIsDetected(String login, VerificationType expected) {
        assertThat(VerificationType.ofLogin(login)).isEqualTo(expected);
    }
}
