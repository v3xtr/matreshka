package com.matreshka.authservice.internal.infrastructure.notification;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "verification.email")
public record EmailChannelProperties(@NotBlank @Email String from) {
}
