package com.matreshka.authservice.internal.components;

import com.matreshka.authservice.delivery.broker.OutboxTopic;
import com.matreshka.authservice.delivery.broker.dto.BrokerEvent;
import com.matreshka.authservice.delivery.broker.port.BrokerEventPublisher;
import com.matreshka.authservice.internal.infrastructure.persistence.OutboxEventEntity;
import com.matreshka.authservice.internal.repo.OutboxEventRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

@Component
@Slf4j
@RequiredArgsConstructor
public class OutboxWorker {

    private final OutboxEventRepository outboxEventRepository;
    private final BrokerEventPublisher brokerProducer;
    private final ObjectMapper objectMapper;

    @Scheduled(fixedRate = 3000)
    @Transactional
    public void processOutboxEntities() {
        List<OutboxEventEntity> entities = outboxEventRepository.findPending();

        if (entities.isEmpty()) return;

        log.info("Обработка {} событий из Outbox", entities.size());

        for (OutboxEventEntity entity : entities) {
            try {
                OutboxTopic outboxTopic = OutboxTopic.byTopic(entity.getTopic());

                BrokerEvent event = objectMapper.readValue(entity.getPayload(), outboxTopic.payloadType());

                brokerProducer.produce(event);

                entity.setProcessed(true);
                outboxEventRepository.save(entity);

                log.info("Событие {} успешно отправлено в топик {}", entity.getId(), outboxTopic.topic());
            } catch (Exception e) {
                log.error("Критическая ошибка при отправке события {}: ", entity.getId(), e);
            }
        }
    }
}
