package com.matreshka.products_service.delivery.broker.port;

import com.matreshka.products_service.delivery.broker.dto.AdvertNotificationEvent;

public interface IBrokerProducer {
    void publishDeleteAdvertEvent(String s3Key);
    void publishAdvertNotification(AdvertNotificationEvent event);
}
