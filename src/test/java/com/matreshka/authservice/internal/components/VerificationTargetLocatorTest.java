package com.matreshka.authservice.internal.components;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.internal.exceptions.UserNotFoundException;
import com.matreshka.authservice.internal.infrastructure.persistence.UserEntity;
import com.matreshka.authservice.internal.repo.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VerificationTargetLocatorTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private VerificationTargetLocator locator;

    @Test
    void findsPhoneStoredInLegacyFormat() {
        UserEntity user = new UserEntity();
        when(userRepository.findByPhone(anyString())).thenReturn(Optional.empty());
        when(userRepository.findByPhone("89991234567")).thenReturn(Optional.of(user));

        assertThat(locator.find("+79991234567", VerificationType.SMS)).containsSame(user);
    }

    @Test
    void findsEmailIgnoringCase() {
        UserEntity user = new UserEntity();
        when(userRepository.findByEmailIgnoreCase("a@b.c")).thenReturn(Optional.of(user));

        assertThat(locator.locate("a@b.c", VerificationType.EMAIL)).isSameAs(user);
    }

    @Test
    void locateFailsForUnknownTarget() {
        when(userRepository.findByEmailIgnoreCase("a@b.c")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> locator.locate("a@b.c", VerificationType.EMAIL)).isInstanceOf(UserNotFoundException.class);
        verify(userRepository).findByEmailIgnoreCase("a@b.c");
    }
}
