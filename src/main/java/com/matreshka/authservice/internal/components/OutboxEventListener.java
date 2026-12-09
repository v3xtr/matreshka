package com.matreshka.authservice.internal.components;

import com.matreshka.authservice.delivery.broker.OutboxTopic;
import com.matreshka.authservice.delivery.broker.dto.BrokerEvent;
import com.matreshka.authservice.internal.infrastructure.persistence.OutboxEventEntity;
import com.matreshka.authservice.internal.repo.OutboxEventRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
@Slf4j
public class OutboxEventListener {

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;
    private final OutboxTraceContext outboxTraceContext;

    @EventListener
    @Transactional
    public void handleBrokerEvent(BrokerEvent brokerEvent) {
        OutboxTopic outboxTopic = OutboxTopic.of(brokerEvent);

        try {
            OutboxEventEntity outBoxEntity = new OutboxEventEntity();
            outBoxEntity.setAggregateId(brokerEvent.aggregateId());
            outBoxEntity.setTopic(outboxTopic.topic());
            outBoxEntity.setPayload(objectMapper.writeValueAsString(brokerEvent));
            outBoxEntity.setProcessed(false);
            outBoxEntity.setTraceParent(outboxTraceContext.currentTraceParent());

            outboxEventRepository.save(outBoxEntity);

            log.info("Outbox record for topic {} saved, aggregate: {}", outboxTopic.topic(), brokerEvent.aggregateId());
        } catch (Exception e) {
            log.error("CRITICAL: failed to create Outbox record for aggregate {}: ", brokerEvent.aggregateId(), e);
            throw new RuntimeException(e);
        }
    }
}
