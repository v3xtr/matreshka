package com.matreshka.authservice.application;

import com.matreshka.authservice.application.model.AuthenticationResult;
import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.delivery.broker.dto.NotificationEvent;
import com.matreshka.authservice.delivery.broker.dto.UserRegisteredEvent;
import com.matreshka.authservice.delivery.http.dto.LoginUserRequest;
import com.matreshka.authservice.delivery.http.dto.LoginUserResponse;
import com.matreshka.authservice.delivery.http.dto.RegisterUserRequest;
import com.matreshka.authservice.delivery.http.dto.RegisterUserResponse;
import com.matreshka.authservice.internal.components.IdGenerator;
import com.matreshka.authservice.internal.components.JwtBuilder;
import com.matreshka.authservice.internal.components.VerificationTargetLocator;
import com.matreshka.authservice.internal.exceptions.InvalidCredentialsException;
import com.matreshka.authservice.internal.exceptions.ConflictException;
import com.matreshka.authservice.internal.exceptions.UnauthorizedException;
import com.matreshka.authservice.internal.infrastructure.mapper.UserMapper;
import com.matreshka.authservice.internal.infrastructure.persistence.UserEntity;
import com.matreshka.authservice.internal.repo.UserRepository;
import com.matreshka.authservice.internal.repo.port.AuthCacheRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceTest {

    private static final Map<String, String> TOKENS = Map.of("accessToken", "access", "refreshToken", "refresh");

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserMapper userMapper;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtBuilder jwtBuilder;

    @Mock
    private IdGenerator idGenerator;

    @Mock
    private AuthCacheRepository authCacheRepository;

    @Mock
    private VerificationTargetLocator targetLocator;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private AuthService authService;

    @Test
    void registerNormalizesContactsPersistsUserAndPublishesEvents() {
        RegisterUserRequest request = new RegisterUserRequest(" User@Mail.RU ", "8 999 123 45 67", "Ivan", "password1");
        when(userRepository.findByEmailIgnoreCase("user@mail.ru")).thenReturn(Optional.empty());
        when(userMapper.toUserEntity(request)).thenReturn(UserEntity.builder().name("Ivan").build());
        when(passwordEncoder.encode("password1")).thenReturn("hash");
        when(idGenerator.generateId()).thenReturn("100", "200");
        when(userRepository.saveAndFlush(any(UserEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(jwtBuilder.generateTokens("100")).thenReturn(TOKENS);
        RegisterUserResponse response = new RegisterUserResponse("100", "Ivan", "+79991234567", "user@mail.ru");
        when(userMapper.toRegisterUserResponse(any())).thenReturn(response);

        AuthenticationResult<RegisterUserResponse> result = authService.register(request);

        ArgumentCaptor<UserEntity> saved = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getId()).isEqualTo("100");
        assertThat(saved.getValue().getEmail()).isEqualTo("user@mail.ru");
        assertThat(saved.getValue().getPhone()).isEqualTo("+79991234567");
        assertThat(saved.getValue().getPassword()).containsExactly('h', 'a', 's', 'h');

        ArgumentCaptor<Object> events = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, times(2)).publishEvent(events.capture());
        assertThat(events.getAllValues().get(0)).isEqualTo(UserRegisteredEvent.ofEmailRegistration("100", "user@mail.ru", "Ivan", "+79991234567"));
        assertThat(events.getAllValues().get(1)).isInstanceOfSatisfying(NotificationEvent.class, event -> {
            assertThat(event.id()).isEqualTo("200");
            assertThat(event.receiverId()).isEqualTo("100");
        });

        verify(authCacheRepository).saveRefreshToken("100", "refresh");
        assertThat(result).isEqualTo(new AuthenticationResult<>(response, "access", "refresh"));
    }

    @Test
    void concurrentRegistrationWithSameEmailIsConflict() {
        RegisterUserRequest request = new RegisterUserRequest("user@mail.ru", "8 999 123 45 67", "Ivan", "password1");
        when(userRepository.findByEmailIgnoreCase("user@mail.ru")).thenReturn(Optional.empty());
        when(userMapper.toUserEntity(request)).thenReturn(UserEntity.builder().name("Ivan").build());
        when(passwordEncoder.encode("password1")).thenReturn("hash");
        when(idGenerator.generateId()).thenReturn("100");
        when(userRepository.saveAndFlush(any(UserEntity.class))).thenThrow(new DataIntegrityViolationException("unique_email"));

        assertThatThrownBy(() -> authService.register(request)).isInstanceOf(ConflictException.class);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void registerRejectsExistingEmail() {
        when(userRepository.findByEmailIgnoreCase("user@mail.ru")).thenReturn(Optional.of(new UserEntity()));

        assertThatThrownBy(() -> authService.register(new RegisterUserRequest("user@mail.ru", "79991234567", "Ivan", "password1")))
                .isInstanceOf(ConflictException.class);

        verify(userRepository, never()).saveAndFlush(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void loginByPhoneIssuesTokens() {
        UserEntity user = UserEntity.builder().id("100").password("hash".toCharArray()).build();
        LoginUserResponse response = new LoginUserResponse("100", "Ivan", "+79991234567", "user@mail.ru");
        when(targetLocator.find("+79991234567", VerificationType.SMS)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password1", "hash")).thenReturn(true);
        when(jwtBuilder.generateTokens("100")).thenReturn(TOKENS);
        when(userMapper.toLoginUserResponse(user)).thenReturn(response);

        AuthenticationResult<LoginUserResponse> result = authService.login(new LoginUserRequest(" +7 999 123 45 67 ", "password1"));

        assertThat(result).isEqualTo(new AuthenticationResult<>(response, "access", "refresh"));
        verify(authCacheRepository).saveRefreshToken("100", "refresh");
    }

    @Test
    void loginWithUnknownUserFails() {
        when(targetLocator.find("user@mail.ru", VerificationType.EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginUserRequest("User@Mail.ru", "password1")))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(passwordEncoder).matches(eq("password1"), anyString());
        verify(jwtBuilder, never()).generateTokens(any());
    }

    @Test
    void loginWithWrongPasswordIssuesNoTokens() {
        UserEntity user = UserEntity.builder().id("100").password("hash".toCharArray()).build();
        when(targetLocator.find("user@mail.ru", VerificationType.EMAIL)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "hash")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginUserRequest("user@mail.ru", "wrong")))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(jwtBuilder, never()).generateTokens(any());
    }

    @Test
    void refreshIssuesAccessTokenForStoredRefreshToken() {
        when(jwtBuilder.extractUserIdFromRefresh("refresh")).thenReturn("100");
        when(authCacheRepository.findRefreshToken("100")).thenReturn("refresh");
        when(jwtBuilder.refreshAccessTokenByRefresh("refresh")).thenReturn("new-access");

        assertThat(authService.refreshAccessToken("refresh")).isEqualTo("new-access");
    }

    @Test
    void refreshRejectsInvalidToken() {
        when(jwtBuilder.extractUserIdFromRefresh("garbage")).thenReturn(null);

        assertThatThrownBy(() -> authService.refreshAccessToken("garbage")).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void refreshRejectsTokenThatDoesNotMatchStoredOne() {
        when(jwtBuilder.extractUserIdFromRefresh("old-refresh")).thenReturn("100");
        when(authCacheRepository.findRefreshToken("100")).thenReturn("current-refresh");

        assertThatThrownBy(() -> authService.refreshAccessToken("old-refresh")).isInstanceOf(UnauthorizedException.class);

        verify(jwtBuilder, never()).refreshAccessTokenByRefresh(any());
    }

    @Test
    void refreshRejectsWhenNoTokenStored() {
        when(jwtBuilder.extractUserIdFromRefresh("refresh")).thenReturn("100");

        assertThatThrownBy(() -> authService.refreshAccessToken("refresh")).isInstanceOf(UnauthorizedException.class);
    }
}
