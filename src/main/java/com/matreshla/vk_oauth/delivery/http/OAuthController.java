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
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

@RestController
@RequestMapping("/api/oauth")
@RequiredArgsConstructor
public class OAuthController {

    private static final String STATE_COOKIE = "vk_oauth_state";
    private static final String STATE_COOKIE_PATH = "/api/oauth";
    private static final int STATE_COOKIE_TTL_SECONDS = 10 * 60;

    private final IOAuthService oAuthService;

    @GetMapping("/vk-url")
    public ResponseEntity<Map<String, String>> authenticate(HttpServletResponse response){
        IOAuthService.AuthorizationUrl authorization = oAuthService.formUrl();

        // Bind the state to this browser: the callback is accepted only from the browser that started the login.
        response.addCookie(buildCookie(STATE_COOKIE, authorization.state(), STATE_COOKIE_PATH, STATE_COOKIE_TTL_SECONDS));

        return ResponseEntity.status(HttpStatus.OK)
                .cacheControl(CacheControl.noStore())
                .body(Map.of("url", authorization.url()));
    }

    @GetMapping("vk-authenticate")
    public ResponseEntity<UserResponseDTO> authenticate(
            String code,
            @RequestParam("device_id") String deviceId,
            String state,
            @CookieValue(name = STATE_COOKIE, required = false) String expectedState,
            HttpServletResponse response){
        response.addCookie(buildCookie(STATE_COOKIE, "", STATE_COOKIE_PATH, 0));

        if (!sameState(state, expectedState)) {
            throw new OAuthStateMismatchException();
        }

        CombinedUserResponseDTO user = oAuthService.authanticate(code, deviceId, state);

        injectTokens(response, user.accessToken(), user.refreshToken());

        return ResponseEntity.ok(user.userResponseDTO());
    }

    private static boolean sameState(String state, String expectedState) {
        if (state == null || expectedState == null) {
            return false;
        }
        return MessageDigest.isEqual(state.getBytes(StandardCharsets.UTF_8), expectedState.getBytes(StandardCharsets.UTF_8));
    }

    private void injectTokens(HttpServletResponse response, String accessToken, String refreshToken) {
        response.addCookie(buildCookie("access_token", accessToken, "/", 15 * 60));
        response.addCookie(buildCookie("refresh_token", refreshToken, "/", 7 * 24 * 60 * 60));
    }

    private static Cookie buildCookie(String name, String value, String path, int maxAgeSeconds) {
        Cookie cookie = new Cookie(name, value);
        cookie.setHttpOnly(true);
        cookie.setSecure(true);
        cookie.setPath(path);
        cookie.setMaxAge(maxAgeSeconds);
        cookie.setAttribute("SameSite", "Lax");
        return cookie;
    }
}
