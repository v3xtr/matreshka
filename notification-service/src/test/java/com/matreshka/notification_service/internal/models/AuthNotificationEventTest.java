package com.matreshka.notification_service.internal.models;

import org.junit.jupiter.api.Test;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class AuthNotificationEventTest {

    private final JacksonJsonDeserializer<AuthNotificationEvent> deserializer =
            new JacksonJsonDeserializer<>(AuthNotificationEvent.class, false);

    @Test
    void legacyPayloadWithoutSenderDeserializes() {
        String json = """
                {"id":"1","receiverId":"u1","message":"welcome","createdAt":"2026-01-02T03:04:05"}
                """;

        AuthNotificationEvent event = deserialize(json);

        assertThat(event).isEqualTo(new AuthNotificationEvent("1", "u1", "welcome", LocalDateTime.of(2026, 1, 2, 3, 4, 5), null));
    }

    @Test
    void payloadWithSenderDeserializes() {
        String json = """
                {"id":"1","receiverId":"u1","message":"hi","createdAt":"2026-01-02T03:04:05","senderId":"u2"}
                """;

        assertThat(deserialize(json).senderId()).isEqualTo("u2");
    }

    private AuthNotificationEvent deserialize(String json) {
        return deserializer.deserialize("auth-notifications-topic", json.getBytes(StandardCharsets.UTF_8));
    }
}
