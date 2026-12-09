package com.matreshka.media_service.application;

import com.matreshka.media_service.internal.infrastructure.persistence.UserEntity;
import com.matreshka.media_service.internal.repo.IUserRepo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.never;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private IUserRepo userRepo;

    @InjectMocks
    private UserService userService;

    @Test
    void processUserPersistsUserWithId() {
        userService.processUser("u1");

        ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepo).save(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo("u1");
    }

    @Test
    void processUserSkipsUserThatAlreadyExists() {
        when(userRepo.existsById("u1")).thenReturn(true);

        userService.processUser("u1");

        verify(userRepo, never()).save(any());
    }
}
