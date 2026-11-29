package com.matreshka.products_service.internal.configs;

import com.matreshka.products_service.delivery.broker.dto.AdvertNotificationEvent;
import com.matreshka.products_service.delivery.broker.port.IBrokerProducer;
import com.matreshka.products_service.internal.infrastructure.persistence.AdvertEntity;
import com.matreshka.products_service.internal.repo.IAdvertRepo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdvertArchiveWorkerTest {

    @Mock IAdvertRepo advertRepo;
    @Mock IBrokerProducer brokerProducer;
    @InjectMocks AdvertArchiveWorker worker;

    private AdvertEntity advert(String owner) {
        AdvertEntity advert = new AdvertEntity();
        advert.setId(UUID.randomUUID());
        advert.setUserId(owner);
        advert.setTitle("Title " + owner);
        return advert;
    }

    @Test
    void doesNothingWhenNothingExpired() {
        when(advertRepo.findExpiredAdverts(any())).thenReturn(List.of());

        worker.archiveExpired();

        verify(advertRepo, never()).markAsArchived(any());
        verifyNoInteractions(brokerProducer);
    }

    @Test
    void archivesAdvertsOlderThanOneMonthAndNotifiesEachOwner() {
        AdvertEntity first = advert("a");
        AdvertEntity second = advert("b");
        ArgumentCaptor<LocalDateTime> cutoff = ArgumentCaptor.forClass(LocalDateTime.class);
        when(advertRepo.findExpiredAdverts(cutoff.capture())).thenReturn(List.of(first, second));

        worker.archiveExpired();

        assertThat(cutoff.getValue()).isCloseTo(LocalDateTime.now().minusMonths(1), within(1, ChronoUnit.MINUTES));
        verify(advertRepo).markAsArchived(List.of(first.getId(), second.getId()));
        ArgumentCaptor<AdvertNotificationEvent> events = ArgumentCaptor.forClass(AdvertNotificationEvent.class);
        verify(brokerProducer, times(2)).publishAdvertNotification(events.capture());
        assertThat(events.getAllValues()).extracting(AdvertNotificationEvent::receiverId).containsExactly("a", "b");
    }

    @Test
    void notificationFailureDoesNotStopOtherNotifications() {
        AdvertEntity first = advert("a");
        AdvertEntity second = advert("b");
        when(advertRepo.findExpiredAdverts(any())).thenReturn(List.of(first, second));
        doThrow(new IllegalStateException("kafka down")).doNothing().when(brokerProducer).publishAdvertNotification(any());

        worker.archiveExpired();

        verify(brokerProducer, times(2)).publishAdvertNotification(any());
    }
}
