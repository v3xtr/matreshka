package com.matreshka.authservice.application;

import com.matreshka.authservice.application.model.AuthenticationResult;
import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.application.port.AuthUseCase;
import com.matreshka.authservice.delivery.broker.dto.NotificationEvent;
import com.matreshka.authservice.delivery.broker.dto.UserRegisteredEvent;
import com.matreshka.authservice.delivery.http.dto.*;
import com.matreshka.authservice.internal.components.IdGenerator;
import com.matreshka.authservice.internal.components.JwtBuilder;
import com.matreshka.authservice.internal.components.VerificationTargetLocator;
import com.matreshka.authservice.internal.configs.PasswordConfig;
import com.matreshka.authservice.internal.exceptions.BadRequestException;
import com.matreshka.authservice.internal.exceptions.ConflictException;
import com.matreshka.authservice.internal.exceptions.UnauthorizedException;
import com.matreshka.authservice.internal.exceptions.UserNotFoundException;
import com.matreshka.authservice.internal.infrastructure.mapper.UserMapper;
import com.matreshka.authservice.internal.infrastructure.persistence.UserEntity;
import com.matreshka.authservice.internal.repo.UserRepository;
import com.matreshka.authservice.internal.repo.port.AuthCacheRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService implements AuthUseCase {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final PasswordConfig passwordEncoder;
    private final JwtBuilder jwtService;
    private final IdGenerator idGenerator;
    private final AuthCacheRepository authCacheRepository;
    private final VerificationTargetLocator targetLocator;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    @Override
    public AuthenticationResult<RegisterUserResponse> register(RegisterUserRequest registerUserRequestDTO) {
        String email = VerificationType.EMAIL.normalize(registerUserRequestDTO.email());
        String phone = VerificationType.SMS.normalize(registerUserRequestDTO.phone());

        log.info("[AUTH-SERVICE] Registering new user");

        userRepository.findByEmailIgnoreCase(email).ifPresent(user -> {
            throw new ConflictException("Пользователь уже существует");
        });

        UserEntity userEntity = userMapper.toUserEntity(registerUserRequestDTO);
        userEntity.setEmail(email);
        userEntity.setPhone(phone);

        String encodedPassword = passwordEncoder.passwordEncoder().encode(registerUserRequestDTO.password());

        UserEntity savedUser = saveToDB(userEntity, encodedPassword);

        UserRegisteredEvent brokerEvent = UserRegisteredEvent.ofEmailRegistration(
                savedUser.getId(),
                savedUser.getEmail(),
                savedUser.getName(),
                savedUser.getPhone()
        );

        eventPublisher.publishEvent(brokerEvent);

        NotificationEvent notificationEvent = new NotificationEvent(
                idGenerator.generateId(),
                savedUser.getId(),
                "Добро пожаловать, " + savedUser.getName() + "!",
                LocalDateTime.now()
        );

        eventPublisher.publishEvent(notificationEvent);

        Map<String, String> tokens = jwtService.generateTokens(savedUser.getId());
        saveRefreshToken(savedUser.getId(), tokens.get("refreshToken"));

        RegisterUserResponse responseDto = userMapper.toRegisterUserResponse(savedUser);

        return new AuthenticationResult<>(responseDto, tokens.get("accessToken"), tokens.get("refreshToken"));
    }

    @Transactional
    @Override
    public AuthenticationResult<LoginUserResponse> login(LoginUserRequest loginUserRequestDTO) {
        String inputLogin = loginUserRequestDTO.login().trim();
        VerificationType loginType = VerificationType.ofLogin(inputLogin);
        log.info("[AUTH-SERVICE] Login attempt, type: {}", loginType);

        UserEntity userEntity = targetLocator.find(loginType.normalize(inputLogin), loginType).orElseThrow(
                () -> new UserNotFoundException("Неверные данные")
        );

        if (!passwordEncoder.passwordEncoder().matches(loginUserRequestDTO.password(), new String(userEntity.getPassword()))) {
            throw new BadRequestException("Неверные данные");
        }

        Map<String, String> tokens = jwtService.generateTokens(userEntity.getId());
        saveRefreshToken(userEntity.getId(), tokens.get("refreshToken"));

        LoginUserResponse responseDto = userMapper.toLoginUserResponse(userEntity);

        return new AuthenticationResult<>(responseDto, tokens.get("accessToken"), tokens.get("refreshToken"));
    }

    @Override
    public String refreshAccessToken(String refreshToken) {
        String userId = jwtService.extractUserIdFromRefresh(refreshToken);

        if (userId == null) {
            throw new UnauthorizedException("Пожалуйста, авторизуйтесь");
        }

        String storedRefreshToken = authCacheRepository.findRefreshToken(userId);

        if (storedRefreshToken == null || !storedRefreshToken.equals(refreshToken)) {
            log.warn("[AUTH-SERVICE] Refresh token not found in store, user: {}", userId);
            throw new UnauthorizedException("Пожалуйста, авторизуйтесь");
        }

        return jwtService.refreshAccessTokenByRefresh(refreshToken);
    }

    @Override
    public void saveRefreshToken(String userId, String refreshToken) {
        authCacheRepository.saveRefreshToken(userId, refreshToken);
    }

    private UserEntity saveToDB(UserEntity userEntity, String encodedPassword) {
        userEntity.setPassword(encodedPassword.toCharArray());

        userEntity.setId(idGenerator.generateId());

        return userRepository.save(userEntity);
    }
}
