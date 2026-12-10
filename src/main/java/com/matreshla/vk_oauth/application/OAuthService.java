package com.matreshla.vk_oauth.application;

import tools.jackson.databind.JsonNode;
import com.matreshla.vk_oauth.application.port.IOAuthService;
import com.matreshla.vk_oauth.delivery.broker.dto.UserRegisteredEvent;
import com.matreshla.vk_oauth.delivery.http.dto.CombinedUserResponseDTO;
import com.matreshla.vk_oauth.delivery.http.dto.UserResponseDTO;
import com.matreshla.vk_oauth.internal.components.IdGenerator;
import com.matreshla.vk_oauth.internal.components.JWTBuilder;
import com.matreshla.vk_oauth.internal.components.OutboxTraceContext;
import com.matreshla.vk_oauth.internal.components.PkceGenerator;
import com.matreshla.vk_oauth.internal.configs.ApplicationVkProperties;
import com.matreshla.vk_oauth.internal.infrastructure.mapper.IUserMapper;
import com.matreshla.vk_oauth.internal.infrastructure.model.UserModel;
import com.matreshla.vk_oauth.internal.infrastructure.persistence.OutboxEventEntity;
import com.matreshla.vk_oauth.internal.infrastructure.persistence.UserEntity;
import com.matreshla.vk_oauth.internal.repo.IUserRepo;
import com.matreshla.vk_oauth.internal.repo.OutboxEventRepository;
import com.matreshla.vk_oauth.internal.repo.port.ITokenCacheRepo;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class OAuthService implements IOAuthService {

    private static final String AUTHORIZE_URL = "https://id.vk.ru/authorize";
    private static final String TOKEN_URL = "https://id.vk.ru/oauth2/auth";
    private static final String USER_INFO_URL = "https://id.vk.ru/oauth2/user_info";
    private static final String USERS_GET_URL = "https://api.vk.com/method/users.get";
    private static final String VK_API_VERSION = "5.199";
    private static final Duration VERIFIER_TTL = Duration.ofMinutes(5);
    private static final String VERIFIER_CACHE_PREFIX = "vk:pkce:";
    private static final String REFRESH_TOKEN_CACHE_PREFIX = "refreshToken:";
    private static final Duration REFRESH_TOKEN_TTL = Duration.ofDays(7);

    private final IUserRepo userRepo;
    private final ApplicationVkProperties applicationProperties;
    private final IUserMapper userMapper;
    private final IdGenerator idGenerator;
    private final JWTBuilder jwtBuilder;
    private final ITokenCacheRepo tokenCacheRepo;
    private final PkceGenerator pkceGenerator;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final OutboxTraceContext outboxTraceContext;

    @Override
    public AuthorizationUrl formUrl() {
        String state = UUID.randomUUID().toString();
        PkceGenerator.PkcePair pkce = pkceGenerator.generate();
        tokenCacheRepo.save(VERIFIER_CACHE_PREFIX + state, pkce.verifier(), VERIFIER_TTL);

        String url = AUTHORIZE_URL
                + "?client_id=" + applicationProperties.getClientId()
                + "&redirect_uri=" + encode(applicationProperties.getRedirectUri())
                + "&response_type=code"
                + "&scope=" + encode("email phone")
                + "&state=" + state
                + "&code_challenge=" + pkce.challenge()
                + "&code_challenge_method=S256";

        log.info("VK authorization started");
        return new AuthorizationUrl(url, state);
    }

    @Override
    @Transactional
    public CombinedUserResponseDTO authanticate(String code, String deviceId, String state) {
        try {
            String codeVerifier = tokenCacheRepo.getAndRemove(VERIFIER_CACHE_PREFIX + state)
                    .orElseThrow(() -> new IllegalStateException("code_verifier not found or expired for state=" + state));

            JsonNode tokenResponse = exchangeCode(code, deviceId, state, codeVerifier);
            String accessToken = tokenResponse.path("access_token").asText(null);
            if (accessToken == null) {
                throw new IllegalStateException("VK ID did not return access_token");
            }

            JsonNode profile = fetchUserInfo(accessToken);
            JsonNode userNode = profile.has("user") ? profile.get("user") : profile;

            String vkId = userNode.path("user_id").asText(null);
            if (vkId == null) {
                throw new IllegalStateException("VK ID did not return user_id in user_info");
            }
            log.debug("VK ID user_info received for vkId: {}", vkId);
            String email = userNode.path("email").asText(null);
            String firstName = userNode.path("first_name").asText(null);
            String lastName = userNode.path("last_name").asText(null);
            String phone = userNode.path("phone").asText(null);
            String avatar = userNode.path("avatar").asText(null);
            String birthday = userNode.path("birthday").asText(null);
            String gender = switch (userNode.path("sex").asInt(0)) {
                case 1 -> "female";
                case 2 -> "male";
                default -> null;
            };
            String city = fetchCity(accessToken);

            return userRepo.findByVkId(vkId)
                    .map(existingUser -> {
                        log.info("User found: {}", existingUser.getVkId());
                        Map<String, String> tokens = jwtBuilder.generateTokens(existingUser.getId());
                        tokenCacheRepo.save(REFRESH_TOKEN_CACHE_PREFIX + existingUser.getId(), tokens.get("refreshToken"), REFRESH_TOKEN_TTL);

                        UserResponseDTO dto = new UserResponseDTO(existingUser.getId(), existingUser.getFirstName(), existingUser.getPhone(), existingUser.getEmail());

                        return new CombinedUserResponseDTO(dto, tokens.get("accessToken"), tokens.get("refreshToken"));
                    })
                    .orElseGet(() -> {
                        log.info("Creating new user with vkId: {}", vkId);
                        String userId = idGenerator.generateId();
                        UserModel userModel = new UserModel(userId, firstName, lastName, email, phone, vkId, avatar, birthday, gender, city);

                        UserEntity userEntity = userMapper.toEntity(userModel);
                        UserEntity savedUser = userRepo.save(userEntity);

                        Map<String, String> tokens = jwtBuilder.generateTokens(savedUser.getId());
                        tokenCacheRepo.save(REFRESH_TOKEN_CACHE_PREFIX + savedUser.getId(), tokens.get("refreshToken"), REFRESH_TOKEN_TTL);

                        UserRegisteredEvent event = userMapper.toEvent(userModel);
                        saveOutboxEvent(savedUser.getId(), event);

                        UserResponseDTO dto = new UserResponseDTO(savedUser.getId(), savedUser.getFirstName(), savedUser.getPhone(), savedUser.getEmail());

                        return new CombinedUserResponseDTO(dto, tokens.get("accessToken"), tokens.get("refreshToken"));
                    });

        } catch (Exception e) {
            log.error("Auth error", e);
            throw new RuntimeException("VK authentication failed", e);
        }
    }

    private void saveOutboxEvent(String userId, UserRegisteredEvent event) {
        String payload = objectMapper.writeValueAsString(event);

        OutboxEventEntity outboxEvent = OutboxEventEntity.builder()
                .aggregateId(userId)
                .topic("user.created")
                .payload(payload)
                .isProcessed(false)
                .traceParent(outboxTraceContext.currentTraceParent())
                .build();

        outboxEventRepository.save(outboxEvent);
    }

    private JsonNode exchangeCode(String code, String deviceId, String state, String codeVerifier) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("grant_type", "authorization_code");
        body.add("code", code);
        body.add("code_verifier", codeVerifier);
        body.add("client_id", applicationProperties.getClientId());
        body.add("device_id", deviceId);
        body.add("redirect_uri", applicationProperties.getRedirectUri());
        body.add("state", state);

        return postForm(TOKEN_URL, body);
    }

    private String fetchCity(String accessToken) {
        try {
            JsonNode response = restClient.get()
                    .uri(USERS_GET_URL + "?fields=city&v=" + VK_API_VERSION + "&access_token=" + encode(accessToken))
                    .retrieve()
                    .body(JsonNode.class);

            if (response.has("error")) {
                log.warn("VK API users.get returned an error while fetching city: code={}, msg={}",
                        response.path("error").path("error_code").asText(), response.path("error").path("error_msg").asText());
                return null;
            }

            JsonNode cityNode = response.path("response").path(0).path("city").path("title");
            return cityNode.isMissingNode() ? null : cityNode.asText(null);
        } catch (Exception e) {
            log.warn("Failed to fetch city from VK API: {}", e.getClass().getSimpleName());
            return null;
        }
    }

    private JsonNode fetchUserInfo(String accessToken) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("client_id", applicationProperties.getClientId());
        body.add("access_token", accessToken);

        return postForm(USER_INFO_URL, body);
    }

    private JsonNode postForm(String url, MultiValueMap<String, String> body) {
        return restClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(body)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    String error = objectMapper.readTree(res.getBody()).path("error").asText("unknown");
                    throw new IllegalStateException("VK ID returned error [" + res.getStatusCode() + "] from " + url + ": " + error);
                })
                .body(JsonNode.class);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
