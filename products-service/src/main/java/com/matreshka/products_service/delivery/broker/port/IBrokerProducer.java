package com.matreshka.products_service.delivery.broker.port;

import com.matreshka.products_service.delivery.broker.dto.AdvertNotificationEvent;
import com.matreshka.products_service.delivery.broker.dto.MediaDeleteEvent;

public interface IBrokerProducer {
    void publishAdvertNotification(AdvertNotificationEvent event);
    void publishMediaDelete(MediaDeleteEvent event);
}
