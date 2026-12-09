package com.matreshla.vk_oauth.internal.components;

import com.matreshla.vk_oauth.delivery.broker.dto.UserRegisteredEvent;
import com.matreshla.vk_oauth.delivery.broker.port.IBrokerProducer;
import com.matreshla.vk_oauth.internal.infrastructure.persistence.OutboxEventEntity;
import com.matreshla.vk_oauth.internal.repo.OutboxEventRepository;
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
    private final IBrokerProducer brokerProducer;
    private final ObjectMapper objectMapper;
    private final OutboxTraceContext outboxTraceContext;

    @Scheduled(fixedRate = 3000)
    @Transactional
    public void processOutboxEntities() {
        List<OutboxEventEntity> entities = outboxEventRepository.findPending();

        if (entities.isEmpty()) return;

        log.info("Processing {} Outbox events", entities.size());

        for (OutboxEventEntity entity : entities) {
            try {
                UserRegisteredEvent eventDto = objectMapper.readValue(entity.getPayload(), UserRegisteredEvent.class);

                log.info("Sending event {}", entity.getId());

                outboxTraceContext.runInTrace(entity.getTraceParent(), "outbox publish " + entity.getTopic(),
                        () -> brokerProducer.produce(eventDto));

                entity.setProcessed(true);
                outboxEventRepository.save(entity);

                log.info("Event {} sent", entity.getId());
            } catch (Exception e) {
                log.error("Critical error while sending event {}: {}", entity.getId(), e.getMessage());
            }
        }
    }
}
