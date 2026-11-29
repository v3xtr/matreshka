package com.matreshka.products_service.delivery.broker;

import com.matreshka.products_service.delivery.broker.dto.AdvertNotificationEvent;
import com.matreshka.products_service.delivery.broker.port.IBrokerProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
@Slf4j
public class AdvertNotificationListener {

    private final IBrokerProducer brokerProducer;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAdvertNotification(AdvertNotificationEvent event) {
        try {
            brokerProducer.publishAdvertNotification(event);
        } catch (Exception e) {
            log.error("Не удалось отправить уведомление {} пользователю {}", event.id(), event.receiverId(), e);
        }
    }
}
