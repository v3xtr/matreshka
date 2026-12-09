package com.matreshla.vk_oauth.application;

import com.matreshla.vk_oauth.delivery.broker.dto.UserRegisteredEvent;
import com.matreshla.vk_oauth.delivery.http.dto.CombinedUserResponseDTO;
import com.matreshla.vk_oauth.internal.components.IdGenerator;
import com.matreshla.vk_oauth.internal.components.JWTBuilder;
import com.matreshla.vk_oauth.internal.components.PkceGenerator;
import com.matreshla.vk_oauth.internal.configs.ApplicationVkProperties;
import com.matreshla.vk_oauth.internal.infrastructure.mapper.IUserMapperImpl;
import com.matreshla.vk_oauth.internal.infrastructure.persistence.OutboxEventEntity;
import com.matreshla.vk_oauth.internal.infrastructure.persistence.UserEntity;
import com.matreshla.vk_oauth.internal.repo.IUserRepo;
import com.matreshla.vk_oauth.internal.repo.OutboxEventRepository;
import com.matreshla.vk_oauth.internal.repo.port.ITokenCacheRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@ExtendWith(MockitoExtension.class)
class OAuthServiceTest {

    private static final String TOKEN_URL = "https://id.vk.ru/oauth2/auth";
    private static final String USER_INFO_URL = "https://id.vk.ru/oauth2/user_info";
    private static final String USER_INFO = """
            {"user":{"user_id":"777","first_name":"Ivan","last_name":"Petrov","email":"i@p.ru","phone":"+7","sex":2}}""";

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @Mock
    private IUserRepo userRepo;
    @Mock
    private IdGenerator idGenerator;
    @Mock
    private JWTBuilder jwtBuilder;
    @Mock
    private ITokenCacheRepo tokenCacheRepo;
    @Mock
    private PkceGenerator pkceGenerator;
    @Mock
    private OutboxEventRepository outboxEventRepository;

    private OAuthService service;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        ApplicationVkProperties properties = new ApplicationVkProperties();
        properties.setClientId("client");
        properties.setRedirectUri("https://app/callback");
        service = new OAuthService(userRepo, properties, new IUserMapperImpl(), idGenerator, jwtBuilder,
                tokenCacheRepo, pkceGenerator, outboxEventRepository, objectMapper, builder.build(),
                new com.matreshla.vk_oauth.internal.components.OutboxTraceContext(io.micrometer.tracing.Tracer.NOOP, io.micrometer.tracing.propagation.Propagator.NOOP));
    }

    @Test
    void formUrlStoresVerifierUnderStateAndBuildsPkceUrl() {
        when(pkceGenerator.generate()).thenReturn(new PkceGenerator.PkcePair("verifier", "challenge"));

        var authorization = service.formUrl();
        String url = authorization.url();

        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(tokenCacheRepo).save(key.capture(), eq("verifier"), eq(Duration.ofMinutes(5)));
        String state = key.getValue().substring("vk:pkce:".length());
        assertThat(authorization.state()).isEqualTo(state);
        assertThat(url).startsWith("https://id.vk.ru/authorize?client_id=client")
                .contains("redirect_uri=https%3A%2F%2Fapp%2Fcallback")
                .contains("scope=email+phone")
                .contains("state=" + state)
                .contains("code_challenge=challenge")
                .endsWith("code_challenge_method=S256");
    }

    @Test
    void authenticateRegistersNewUserAndWritesOutboxEvent() {
        stubVk();
        when(userRepo.findByVkId("777")).thenReturn(Optional.empty());
        when(idGenerator.generateId()).thenReturn("100000000001");
        when(userRepo.save(any(UserEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jwtBuilder.generateTokens("100000000001")).thenReturn(Map.of("accessToken", "a", "refreshToken", "r"));

        CombinedUserResponseDTO result = service.authanticate("code", "device", "state");

        server.verify();
        assertThat(result.accessToken()).isEqualTo("a");
        assertThat(result.refreshToken()).isEqualTo("r");
        assertThat(result.userResponseDTO().id()).isEqualTo("100000000001");
        assertThat(result.userResponseDTO().email()).isEqualTo("i@p.ru");
        verify(tokenCacheRepo).save("refreshToken:100000000001", "r", Duration.ofDays(7));

        ArgumentCaptor<UserEntity> saved = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepo).save(saved.capture());
        assertThat(saved.getValue().getVkId()).isEqualTo("777");

        ArgumentCaptor<OutboxEventEntity> outbox = ArgumentCaptor.forClass(OutboxEventEntity.class);
        verify(outboxEventRepository).save(outbox.capture());
        assertThat(outbox.getValue().getTopic()).isEqualTo("user.created");
        assertThat(outbox.getValue().isProcessed()).isFalse();
        UserRegisteredEvent event = objectMapper.readValue(outbox.getValue().getPayload(), UserRegisteredEvent.class);
        assertThat(event.id()).isEqualTo("100000000001");
        assertThat(event.name()).isEqualTo("Ivan");
        assertThat(event.gender()).isEqualTo("male");
        assertThat(event.city()).isEqualTo("Moscow");
        assertThat(event.source()).isEqualTo("VK");
    }

    @Test
    void authenticateLogsInExistingUserWithoutOutboxEvent() {
        stubVk();
        UserEntity existing = new UserEntity("42", "Ivan", "+7", "i@p.ru", "777");
        when(userRepo.findByVkId("777")).thenReturn(Optional.of(existing));
        when(jwtBuilder.generateTokens("42")).thenReturn(Map.of("accessToken", "a", "refreshToken", "r"));

        CombinedUserResponseDTO result = service.authanticate("code", "device", "state");

        assertThat(result.userResponseDTO().id()).isEqualTo("42");
        verify(tokenCacheRepo).save("refreshToken:42", "r", Duration.ofDays(7));
        verify(userRepo, never()).save(any());
        verify(outboxEventRepository, never()).save(any());
    }

    @Test
    void authenticateFailsWhenVerifierExpired() {
        when(tokenCacheRepo.getAndRemove("vk:pkce:state")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.authanticate("code", "device", "state"))
                .isInstanceOf(RuntimeException.class)
                .hasCauseInstanceOf(IllegalStateException.class);
        verify(userRepo, never()).findByVkId(anyString());
    }

    @Test
    void authenticateFailsWhenVkRejectsCode() {
        when(tokenCacheRepo.getAndRemove("vk:pkce:state")).thenReturn(Optional.of("verifier"));
        server.expect(requestTo(TOKEN_URL))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON).body("{\"error\":\"invalid_grant\"}"));

        assertThatThrownBy(() -> service.authanticate("code", "device", "state"))
                .isInstanceOf(RuntimeException.class)
                .rootCause().hasMessageContaining("invalid_grant");
        verify(userRepo, never()).findByVkId(anyString());
    }

    private void stubVk() {
        when(tokenCacheRepo.getAndRemove("vk:pkce:state")).thenReturn(Optional.of("verifier"));
        server.expect(requestTo(TOKEN_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().formDataContains(Map.of("code", "code", "code_verifier", "verifier", "device_id", "device")))
                .andRespond(withSuccess("{\"access_token\":\"vk-token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(USER_INFO_URL))
                .andRespond(withSuccess(USER_INFO, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.vk.com/method/users.get?fields=city&v=5.199&access_token=vk-token"))
                .andRespond(withSuccess("{\"response\":[{\"city\":{\"title\":\"Moscow\"}}]}", MediaType.APPLICATION_JSON));
    }
}
