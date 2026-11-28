package com.matreshla.vk_oauth.delivery.http;

import com.matreshla.vk_oauth.application.port.IOAuthService;
import com.matreshla.vk_oauth.delivery.http.dto.CombinedUserResponseDTO;
import com.matreshla.vk_oauth.delivery.http.dto.UserResponseDTO;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/oauth")
@RequiredArgsConstructor
public class OAuthController {

    private final IOAuthService oAuthService;

    @GetMapping("/vk-url")
    public ResponseEntity<Map<String, String>> authenticate(){
        String url = oAuthService.formUrl();
        return ResponseEntity.status(HttpStatus.OK)
                .cacheControl(CacheControl.noStore())
                .body(Map.of("url", url));
    }

    @GetMapping("vk-authenticate")
    public ResponseEntity<UserResponseDTO> authenticate(
            String code,
            @RequestParam("device_id") String deviceId,
            String state,
            HttpServletResponse response){
        CombinedUserResponseDTO user = oAuthService.authanticate(code, deviceId, state);

        injectTokens(response, user.accessToken(), user.refreshToken());

        return ResponseEntity.ok(user.userResponseDTO());
    }

    private void injectTokens(HttpServletResponse response, String accessToken, String refreshToken) {
        Cookie accessCookie = new Cookie("access_token", accessToken);
        accessCookie.setHttpOnly(true);
        accessCookie.setSecure(true);
        accessCookie.setPath("/");
        accessCookie.setMaxAge(15 * 60);
        response.addCookie(accessCookie);

        Cookie refreshCookie = new Cookie("refresh_token", refreshToken);
        refreshCookie.setHttpOnly(true);
        refreshCookie.setSecure(true);
        refreshCookie.setPath("/");
        refreshCookie.setMaxAge(7 * 24 * 60 * 60);
        response.addCookie(refreshCookie);
    }}
