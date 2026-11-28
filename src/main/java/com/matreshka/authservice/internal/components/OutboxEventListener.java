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

/**
 * Сохраняет событие в Outbox в той же транзакции, что и бизнес-операцию.
 * Отправкой в Kafka занимается {@link OutboxWorker} — так событие не теряется,
 * если брокер недоступен в момент коммита.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class OutboxEventListener {

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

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

            outboxEventRepository.save(outBoxEntity);

            log.info("Outbox запись для топика {} сохранена, агрегат: {}", outboxTopic.topic(), brokerEvent.aggregateId());
        } catch (Exception e) {
            log.error("КРИТИЧЕСКАЯ ОШИБКА при создании Outbox записи для агрегата {}: ", brokerEvent.aggregateId(), e);
            throw new RuntimeException(e);
        }
    }
}
