package com.matreshka.products_service.application;

import com.matreshka.products_service.delivery.broker.dto.UserRegisteredEvent;
import com.matreshka.products_service.internal.infrastructure.persistence.UserEntity;
import com.matreshka.products_service.internal.infrastructure.persistence.mapper.IUserMapper;
import com.matreshka.products_service.internal.repo.IUserRepo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock IUserRepo userRepo;
    @Mock IUserMapper userMapper;
    @InjectMocks UserService service;

    @Test
    void savesMappedUser() {
        UserRegisteredEvent event = new UserRegisteredEvent("u1");
        UserEntity user = UserEntity.builder().id("u1").build();
        when(userMapper.toEntity(event)).thenReturn(user);

        service.processUser(event);

        verify(userRepo).save(user);
    }

    @Test
    void processUserSkipsUserThatAlreadyExists() {
        when(userRepo.existsById("u1")).thenReturn(true);

        service.processUser(new UserRegisteredEvent("u1"));

        verify(userRepo, never()).save(any());
        verifyNoInteractions(userMapper);
    }

    @Test
    void saveFailureIsSwallowed() {
        when(userMapper.toEntity(any())).thenReturn(new UserEntity());
        when(userRepo.save(any())).thenThrow(new IllegalStateException("duplicate"));

        assertThatNoException().isThrownBy(() -> service.processUser(new UserRegisteredEvent("u1")));
    }
}
