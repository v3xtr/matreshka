package com.matreshka.products_service.internal.configs;

import com.matreshka.products_service.delivery.broker.dto.AdvertNotificationEvent;
import com.matreshka.products_service.internal.infrastructure.persistence.AdvertEntity;
import com.matreshka.products_service.internal.repo.IAdvertRepo;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class AdvertArchiveWorker {

    private final IAdvertRepo advertRepo;
    private final ApplicationEventPublisher eventPublisher;

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void archiveExpired() {
        LocalDateTime cutoff = LocalDateTime.now().minusMonths(1);
        List<AdvertEntity> expired = advertRepo.findExpiredAdverts(cutoff);

        if (expired.isEmpty()) return;

        List<UUID> ids = expired.stream().map(AdvertEntity::getId).toList();
        advertRepo.markAsArchived(ids);

        expired.forEach(advert -> eventPublisher.publishEvent(new AdvertNotificationEvent(
                UUID.randomUUID().toString(),
                advert.getUserId(),
                "Ваше объявление \"" + advert.getTitle() + "\" перенесено в архив по истечении срока размещения",
                LocalDateTime.now()
        )));

        log.info("[AdvertArchiveWorker] Заархивировано {} объявлений", ids.size());
    }
}
