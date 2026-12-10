package com.matreshka.products_service.delivery.broker;

import com.matreshka.products_service.delivery.broker.dto.AdvertNotificationEvent;
import com.matreshka.products_service.delivery.broker.dto.MediaDeleteEvent;
import com.matreshka.products_service.delivery.broker.port.IBrokerProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class BrokerProducer implements IBrokerProducer {

    private final StreamBridge streamBridge;

    public void publishAdvertNotification(AdvertNotificationEvent event) {
        boolean sent = streamBridge.send("advertNotification-out-0", event);

        if(!sent){
            log.error("Failed to send message to advertNotification-out-0");
        }
    }

    public void publishMediaDelete(MediaDeleteEvent event) {
        boolean sent = streamBridge.send("mediaDeleteRequest-out-0", event);

        if (!sent) {
            log.error("Failed to send media delete request for video {}", event.id());
        }
    }
}
