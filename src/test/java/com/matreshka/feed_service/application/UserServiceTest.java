package com.matreshka.feed_service.application;

import com.matreshka.feed_service.delivery.broker.dto.UserRegisteredEvent;
import com.matreshka.feed_service.delivery.broker.dto.UserUpdatedEvent;
import com.matreshka.feed_service.internal.infrastructure.mapper.IUserMapper;
import com.matreshka.feed_service.internal.infrastructure.persistence.UserEntity;
import com.matreshka.feed_service.internal.repo.IUserRepo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock IUserRepo userRepo;
    @Mock IUserMapper userMapper;
    @InjectMocks UserService userService;

    @Test
    void processUserSavesMappedEntity() {
        UserRegisteredEvent event = new UserRegisteredEvent("id", "name", "avatar");
        UserEntity user = new UserEntity();
        when(userMapper.toEntity(event)).thenReturn(user);

        userService.processUser(event);

        verify(userRepo).save(user);
    }

    @Test
    void processUserSkipsUserThatAlreadyExists() {
        when(userRepo.existsById("u1")).thenReturn(true);

        userService.processUser(new UserRegisteredEvent("u1", "name", "avatar"));

        verify(userRepo, never()).save(any());
        verifyNoInteractions(userMapper);
    }

    @Test
    void processUpdatedUserSavesMappedEntity() {
        UserUpdatedEvent event = new UserUpdatedEvent("id", "avatar", "name", "4.5");
        UserEntity user = new UserEntity();
        when(userMapper.toEntity(event)).thenReturn(user);

        userService.processUpdatedUser(event);

        verify(userRepo).save(user);
    }
}
