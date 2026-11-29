package com.matreshka.profile_service.delivery.broker;

import com.matreshka.profile_service.application.port.IProfileService;
import com.matreshka.profile_service.delivery.broker.dto.MediaCreatedEvent;
import com.matreshka.profile_service.delivery.broker.dto.UserRegisteredEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class BrokerConsumerTest {

    @Mock
    private IProfileService profileService;

    @InjectMocks
    private BrokerConsumer brokerConsumer;

    @Test
    void consumeUserDelegatesToProfileService() {
        UserRegisteredEvent event = new UserRegisteredEvent("u1", "Ivan", "i@x.ru", "+7", "a.png", "Moscow");

        brokerConsumer.consumeUser().accept(event);

        verify(profileService).processUser(event);
    }

    @Test
    void consumeMediaUpdatesAvatar() {
        brokerConsumer.consumeMedia().accept(new MediaCreatedEvent("u1", "a.png"));

        verify(profileService).updateUserAvatar("a.png", "u1");
    }

    @Test
    void userRegisteredEventDeserializesUserIdAliasAvatarAndCity() {
        String json = """
                {"userId":"u1","name":"Ivan","email":"i@x.ru","phone":"+7","avatar":"a.png","city":"Moscow","extra":1}
                """;

        UserRegisteredEvent event = JsonMapper.builder().build().readValue(json, UserRegisteredEvent.class);

        assertThat(event).isEqualTo(new UserRegisteredEvent("u1", "Ivan", "i@x.ru", "+7", "a.png", "Moscow"));
    }

    @Test
    void mediaCreatedEventIgnoresUnknownFields() {
        MediaCreatedEvent event = JsonMapper.builder().build()
                .readValue("{\"userId\":\"u1\",\"avatarUrl\":\"a.png\",\"size\":10}", MediaCreatedEvent.class);

        assertThat(event).isEqualTo(new MediaCreatedEvent("u1", "a.png"));
    }
}
