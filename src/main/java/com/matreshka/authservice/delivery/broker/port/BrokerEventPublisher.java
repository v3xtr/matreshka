package com.matreshka.authservice.delivery.broker.port;

import com.matreshka.authservice.delivery.broker.dto.BrokerEvent;

public interface BrokerEventPublisher {
    void produce(BrokerEvent event);
}
