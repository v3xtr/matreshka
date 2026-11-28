package com.matreshla.vk_oauth.internal.infrastructure.model;

public record UserModel(
        String userId,
        String firstName,
        String lastName,
        String email,
        String phone,
        String vkId,
        String avatar,
        String birthday,
        String gender,
        String city
) {
}
