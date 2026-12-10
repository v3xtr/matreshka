package com.matreshka.products_service.delivery.broker;

import com.matreshka.products_service.delivery.broker.dto.AdvertVideoReleasedEvent;
import com.matreshka.products_service.delivery.broker.dto.MediaDeleteEvent;
import com.matreshka.products_service.delivery.broker.port.IBrokerProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdvertVideoReleasedListener {

    private final IBrokerProducer brokerProducer;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAdvertVideoReleased(AdvertVideoReleasedEvent event) {
        try {
            brokerProducer.publishMediaDelete(new MediaDeleteEvent(event.videoId(), null));
        } catch (RuntimeException e) {
            log.error("Failed to request deletion of video {} of a deleted advert", event.videoId(), e);
        }
    }
}
