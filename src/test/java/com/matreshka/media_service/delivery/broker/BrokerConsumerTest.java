package com.matreshka.media_service.delivery.broker;

import com.matreshka.media_service.application.port.IMediaService;
import com.matreshka.media_service.application.port.IUserService;
import com.matreshka.media_service.delivery.broker.dto.MediaDeleteEvent;
import com.matreshka.media_service.delivery.broker.dto.UserRegisteredEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class BrokerConsumerTest {

    @Mock
    private IUserService userService;
    @Mock
    private IMediaService mediaService;

    @InjectMocks
    private BrokerConsumer brokerConsumer;

    @Test
    void consumeUserProcessesUser() {
        brokerConsumer.consumeUser().accept(new UserRegisteredEvent("u1"));

        verify(userService).processUser("u1");
    }

    @Test
    void consumeUserCreatedProcessesUser() {
        brokerConsumer.consumeUserCreated().accept(new UserRegisteredEvent("u2"));

        verify(userService).processUser("u2");
    }

    @Test
    void consumeMediaDeleteDelegatesToService() {
        MediaDeleteEvent event = new MediaDeleteEvent(UUID.randomUUID(), "k");

        brokerConsumer.consumeMediaDelete().accept(event);

        verify(mediaService).deleteVideo(event);
    }

    @Test
    void userEventAcceptsUserIdAliasAndIgnoresUnknownFields() throws Exception {
        UserRegisteredEvent event = new ObjectMapper()
                .readValue("{\"userId\":\"u3\",\"email\":\"x\"}", UserRegisteredEvent.class);

        assertThat(event.id()).isEqualTo("u3");
    }
}
