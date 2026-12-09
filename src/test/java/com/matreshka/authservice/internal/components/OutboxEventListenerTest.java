package com.matreshka.authservice.internal.components;

import com.matreshka.authservice.delivery.broker.dto.UserRegisteredEvent;
import com.matreshka.authservice.internal.infrastructure.persistence.OutboxEventEntity;
import com.matreshka.authservice.internal.repo.OutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxEventListenerTest {

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Test
    void storesSerializedEventAsPendingOutboxRecord() {
        UserRegisteredEvent event = UserRegisteredEvent.ofEmailRegistration("100", "a@b.c", "Ivan", "+79991234567");

        new OutboxEventListener(outboxEventRepository, objectMapper, new OutboxTraceContext(io.micrometer.tracing.Tracer.NOOP, io.micrometer.tracing.propagation.Propagator.NOOP)).handleBrokerEvent(event);

        ArgumentCaptor<OutboxEventEntity> saved = ArgumentCaptor.forClass(OutboxEventEntity.class);
        verify(outboxEventRepository).save(saved.capture());
        assertThat(saved.getValue().getAggregateId()).isEqualTo("100");
        assertThat(saved.getValue().getTopic()).isEqualTo("user.created");
        assertThat(saved.getValue().isProcessed()).isFalse();
        assertThat(objectMapper.readValue(saved.getValue().getPayload(), UserRegisteredEvent.class)).isEqualTo(event);
    }

    @Test
    void persistenceFailureIsPropagatedToRollBackCaller() {
        when(outboxEventRepository.save(any())).thenThrow(new IllegalStateException("db down"));
        OutboxEventListener listener = new OutboxEventListener(outboxEventRepository, objectMapper, new OutboxTraceContext(io.micrometer.tracing.Tracer.NOOP, io.micrometer.tracing.propagation.Propagator.NOOP));

        assertThatThrownBy(() -> listener.handleBrokerEvent(UserRegisteredEvent.ofEmailRegistration("100", "a@b.c", "Ivan", "+7")))
                .isInstanceOf(RuntimeException.class)
                .hasRootCauseMessage("db down");
    }
}
