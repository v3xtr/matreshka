package com.matreshka.authservice.delivery.broker;

import com.matreshka.authservice.delivery.broker.dto.NotificationEvent;
import com.matreshka.authservice.delivery.broker.dto.UserRegisteredEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OutboxTopicTest {

    @Test
    void mapsEventsToTopicsAndBindings() {
        OutboxTopic userCreated = OutboxTopic.of(UserRegisteredEvent.ofEmailRegistration("1", "a@b.c", "Ivan", "+7"));
        OutboxTopic notification = OutboxTopic.of(new NotificationEvent("2", "1", "hi", LocalDateTime.now()));

        assertThat(userCreated).isEqualTo(OutboxTopic.USER_CREATED);
        assertThat(userCreated.topic()).isEqualTo("user.created");
        assertThat(userCreated.binding()).isEqualTo("outputMappingFunc-out-0");
        assertThat(notification).isEqualTo(OutboxTopic.AUTH_NOTIFICATION);
        assertThat(notification.topic()).isEqualTo("auth-notifications-topic");
        assertThat(notification.binding()).isEqualTo("outputNotificationFunc-out-0");
    }

    @ParameterizedTest
    @EnumSource(OutboxTopic.class)
    void byTopicResolvesEveryTopic(OutboxTopic topic) {
        assertThat(OutboxTopic.byTopic(topic.topic())).isEqualTo(topic);
    }

    @Test
    void byTopicRejectsUnknownTopic() {
        assertThatThrownBy(() -> OutboxTopic.byTopic("unknown")).isInstanceOf(IllegalArgumentException.class);
    }
}
