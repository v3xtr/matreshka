package com.matreshka.authservice.internal.infrastructure.notification;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "sms.ru")
public record SmsRuProperties(@NotBlank String apiId) {
}
