package com.matreshla.vk_oauth.delivery.http.dto;

public record UserResponseDTO(
        String id,
        String name,
        String phone,
        String email
) {
}