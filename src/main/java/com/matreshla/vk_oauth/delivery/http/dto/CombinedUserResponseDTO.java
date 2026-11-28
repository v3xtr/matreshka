package com.matreshla.vk_oauth.delivery.http.dto;

public record CombinedUserResponseDTO(
        UserResponseDTO userResponseDTO,
        String accessToken,
        String refreshToken
) {
}
