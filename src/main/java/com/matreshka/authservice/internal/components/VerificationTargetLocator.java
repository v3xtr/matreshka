package com.matreshka.authservice.internal.components;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.internal.exceptions.UserNotFoundException;
import com.matreshka.authservice.internal.infrastructure.persistence.UserEntity;
import com.matreshka.authservice.internal.repo.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Единая точка поиска пользователя по email или телефону:
 * email ищется без учёта регистра, телефон — во всех форматах, в которых он мог быть сохранён.
 */
@Component
@RequiredArgsConstructor
public class VerificationTargetLocator {

    private final UserRepository userRepository;

    public Optional<UserEntity> find(String normalizedTarget, VerificationType type) {
        return type.lookupVariants(normalizedTarget).stream()
                .map(variant -> findByVariant(variant, type))
                .flatMap(Optional::stream)
                .findFirst();
    }

    public UserEntity locate(String normalizedTarget, VerificationType type) {
        return find(normalizedTarget, type).orElseThrow(
                () -> new UserNotFoundException("Пользователь не найден")
        );
    }

    private Optional<UserEntity> findByVariant(String variant, VerificationType type) {
        return switch (type) {
            case EMAIL -> userRepository.findByEmailIgnoreCase(variant);
            case SMS -> userRepository.findByPhone(variant);
        };
    }
}
