package com.matreshla.vk_oauth.delivery.broker.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record UserRegisteredEvent(
        String id,
        String name,
        String lastName,
        String phone,
        String email,
        String avatar,
        String birthday,
        String gender,
        String source,
        String city
) {
}
