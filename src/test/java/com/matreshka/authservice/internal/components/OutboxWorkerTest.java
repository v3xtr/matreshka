package com.matreshka.authservice.internal.components;

import com.matreshka.authservice.delivery.broker.dto.BrokerEvent;
import com.matreshka.authservice.delivery.broker.dto.NotificationEvent;
import com.matreshka.authservice.delivery.broker.port.BrokerEventPublisher;
import com.matreshka.authservice.internal.infrastructure.persistence.OutboxEventEntity;
import com.matreshka.authservice.internal.repo.OutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxWorkerTest {

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private BrokerEventPublisher brokerEventPublisher;

    private OutboxWorker worker() {
        return new OutboxWorker(outboxEventRepository, brokerEventPublisher, objectMapper, new OutboxTraceContext(io.micrometer.tracing.Tracer.NOOP, io.micrometer.tracing.propagation.Propagator.NOOP));
    }

    private OutboxEventEntity entity(String topic, BrokerEvent event) {
        return OutboxEventEntity.builder().id(1L).topic(topic).payload(objectMapper.writeValueAsString(event)).build();
    }

    @Test
    void publishesPendingEventAndMarksItProcessed() {
        NotificationEvent event = new NotificationEvent("1", "100", "hi", LocalDateTime.of(2026, 1, 1, 12, 0));
        OutboxEventEntity entity = entity("auth-notifications-topic", event);
        when(outboxEventRepository.findPending()).thenReturn(List.of(entity));

        worker().processOutboxEntities();

        verify(brokerEventPublisher).produce(event);
        verify(outboxEventRepository).save(entity);
        assertThat(entity.isProcessed()).isTrue();
    }

    @Test
    void failedEventStaysPendingAndDoesNotBlockOthers() {
        NotificationEvent event = new NotificationEvent("1", "100", "hi", LocalDateTime.of(2026, 1, 1, 12, 0));
        OutboxEventEntity failing = entity("auth-notifications-topic", event);
        OutboxEventEntity unknown = entity("unknown-topic", event);
        when(outboxEventRepository.findPending()).thenReturn(List.of(failing, unknown));
        doThrow(new RuntimeException("broker down")).when(brokerEventPublisher).produce(event);

        worker().processOutboxEntities();

        assertThat(failing.isProcessed()).isFalse();
        assertThat(unknown.isProcessed()).isFalse();
        verify(outboxEventRepository, never()).save(any());
    }

    @Test
    void doesNothingWithoutPendingEvents() {
        when(outboxEventRepository.findPending()).thenReturn(List.of());

        worker().processOutboxEntities();

        verifyNoInteractions(brokerEventPublisher);
    }
}
