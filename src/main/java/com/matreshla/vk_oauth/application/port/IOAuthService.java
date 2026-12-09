package com.matreshla.vk_oauth.application.port;

import com.matreshla.vk_oauth.delivery.http.dto.CombinedUserResponseDTO;

public interface IOAuthService {
    AuthorizationUrl formUrl();
    CombinedUserResponseDTO authanticate(String code, String deviceId, String state);

    record AuthorizationUrl(String url, String state) {
    }
}
