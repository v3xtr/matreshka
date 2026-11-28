package com.matreshka.authservice.delivery.broker;

import com.matreshka.authservice.delivery.broker.dto.BrokerEvent;
import com.matreshka.authservice.delivery.broker.port.BrokerEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class BrokerProducer implements BrokerEventPublisher {

    private final StreamBridge streamBridge;

    public void produce(BrokerEvent event){
        String binding = OutboxTopic.of(event).binding();

        boolean sent = streamBridge.send(binding, event);

        if(!sent){
            log.error("Failed to send event to binding: {}", binding);
            throw new RuntimeException("Ошибка сервера");
        }
    }
}
