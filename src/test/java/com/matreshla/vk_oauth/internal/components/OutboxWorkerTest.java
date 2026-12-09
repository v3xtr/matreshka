package com.matreshla.vk_oauth.internal.components;

import com.matreshla.vk_oauth.delivery.broker.dto.UserRegisteredEvent;
import com.matreshla.vk_oauth.delivery.broker.port.IBrokerProducer;
import com.matreshla.vk_oauth.internal.infrastructure.persistence.OutboxEventEntity;
import com.matreshla.vk_oauth.internal.repo.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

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
    private IBrokerProducer brokerProducer;

    private OutboxWorker worker;

    @BeforeEach
    void setUp() {
        worker = new OutboxWorker(outboxEventRepository, brokerProducer, objectMapper, new OutboxTraceContext(io.micrometer.tracing.Tracer.NOOP, io.micrometer.tracing.propagation.Propagator.NOOP));
    }

    @Test
    void publishesPendingEventsAndMarksThemProcessed() {
        UserRegisteredEvent event = new UserRegisteredEvent("1", "Ivan", "Petrov", null, "i@p.ru", null, null, "male", "VK", "Moscow");
        OutboxEventEntity entity = entity(objectMapper.writeValueAsString(event));
        when(outboxEventRepository.findPending()).thenReturn(List.of(entity));

        worker.processOutboxEntities();

        verify(brokerProducer).produce(event);
        verify(outboxEventRepository).save(entity);
        assertThat(entity.isProcessed()).isTrue();
    }

    @Test
    void doesNothingWhenNoPendingEvents() {
        when(outboxEventRepository.findPending()).thenReturn(List.of());

        worker.processOutboxEntities();

        verifyNoInteractions(brokerProducer);
    }

    @Test
    void leavesEventUnprocessedWhenBrokerFailsAndContinuesWithOthers() {
        UserRegisteredEvent first = new UserRegisteredEvent("1", "A", null, null, null, null, null, null, "VK", null);
        UserRegisteredEvent second = new UserRegisteredEvent("2", "B", null, null, null, null, null, null, "VK", null);
        OutboxEventEntity failing = entity(objectMapper.writeValueAsString(first));
        OutboxEventEntity ok = entity(objectMapper.writeValueAsString(second));
        when(outboxEventRepository.findPending()).thenReturn(List.of(failing, ok));
        doThrow(new RuntimeException("down")).when(brokerProducer).produce(first);

        worker.processOutboxEntities();

        assertThat(failing.isProcessed()).isFalse();
        assertThat(ok.isProcessed()).isTrue();
        verify(outboxEventRepository, never()).save(failing);
        verify(outboxEventRepository).save(ok);
    }

    @Test
    void skipsMalformedPayload() {
        OutboxEventEntity broken = entity("not-json");
        when(outboxEventRepository.findPending()).thenReturn(List.of(broken));

        worker.processOutboxEntities();

        verify(brokerProducer, never()).produce(any());
        assertThat(broken.isProcessed()).isFalse();
    }

    private OutboxEventEntity entity(String payload) {
        return OutboxEventEntity.builder().aggregateId("1").topic("user.created").payload(payload).build();
    }
}
