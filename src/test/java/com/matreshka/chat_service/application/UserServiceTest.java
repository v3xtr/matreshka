package com.matreshka.chat_service.application;

import com.matreshka.chat_service.delivery.broker.dto.UserRegisteredEvent;
import com.matreshka.chat_service.internal.infrastructure.mapper.IUserMapper;
import com.matreshka.chat_service.internal.infrastructure.persistence.MessageDocument;
import com.matreshka.chat_service.internal.infrastructure.persistence.UserEntity;
import com.matreshka.chat_service.internal.repo.IMessageRepo;
import com.matreshka.chat_service.internal.repo.IUserRepo;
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

    @Mock
    private IUserRepo userRepo;
    @Mock
    private IUserMapper userMapper;
    @Mock
    private IMessageRepo chatRepo;
    @InjectMocks
    private UserService userService;

    @Test
    void processUserPersistsMappedUserAndDocument() {
        UserRegisteredEvent event = new UserRegisteredEvent("u1");
        UserEntity entity = new UserEntity("u1");
        MessageDocument document = new MessageDocument();
        when(userMapper.toEntity(event)).thenReturn(entity);
        when(userMapper.toDocument(event)).thenReturn(document);

        userService.processUser(event);

        verify(chatRepo).save(document);
        verify(userRepo).save(entity);
    }

    @Test
    void processUserSkipsUserThatAlreadyExists() {
        when(userRepo.existsById("u1")).thenReturn(true);

        userService.processUser(new UserRegisteredEvent("u1"));

        verify(userRepo, never()).save(any());
        verifyNoInteractions(chatRepo);
    }
}
