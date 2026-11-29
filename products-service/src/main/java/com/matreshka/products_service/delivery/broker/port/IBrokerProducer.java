package com.matreshka.products_service.delivery.broker.port;

import com.matreshka.products_service.delivery.broker.dto.AdvertNotificationEvent;

public interface IBrokerProducer {
    void publishAdvertNotification(AdvertNotificationEvent event);
}
