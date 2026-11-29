package com.matreshka.chat_service.delivery.broker;

import com.matreshka.chat_service.application.port.IUserService;
import com.matreshka.chat_service.delivery.broker.dto.UserRegisteredEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class BrokerConsumerTest {

    @Mock
    private IUserService userService;
    @InjectMocks
    private BrokerConsumer brokerConsumer;

    @Test
    void consumeUserDelegatesToUserService() {
        UserRegisteredEvent event = new UserRegisteredEvent("u1");

        brokerConsumer.consumeUser().accept(event);

        verify(userService).processUser(event);
    }
}
