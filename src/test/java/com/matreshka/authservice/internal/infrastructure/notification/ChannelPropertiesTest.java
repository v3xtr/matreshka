package com.matreshka.authservice.internal.infrastructure.notification;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class ChannelPropertiesTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(PropertiesConfig.class);

    @Test
    void bindsValidSettings() {
        contextRunner.withPropertyValues("verification.email.from=noreply@matreshka.ru", "sms.ru.api-id=key")
                .run(context -> {
                    assertThat(context.getBean(EmailChannelProperties.class).from()).isEqualTo("noreply@matreshka.ru");
                    assertThat(context.getBean(SmsRuProperties.class).apiId()).isEqualTo("key");
                });
    }

    @Test
    void failsFastWhenSettingsAreMissing() {
        contextRunner.withPropertyValues("verification.email.from=", "sms.ru.api-id=")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void failsFastOnMalformedSenderAddress() {
        contextRunner.withPropertyValues("verification.email.from=not-an-email", "sms.ru.api-id=key")
                .run(context -> assertThat(context).hasFailed());
    }

    @Configuration
    @EnableConfigurationProperties({EmailChannelProperties.class, SmsRuProperties.class})
    static class PropertiesConfig {
    }
}
