package com.matreshka.products_service.application;

import com.matreshka.products_service.application.port.IMediaService;
import com.matreshka.products_service.delivery.broker.dto.MediaEvent;
import com.matreshka.products_service.internal.infrastructure.exception.NotFoundException;
import com.matreshka.products_service.internal.infrastructure.persistence.AdvertEntity;
import com.matreshka.products_service.internal.infrastructure.persistence.MediaEntity;
import com.matreshka.products_service.internal.infrastructure.persistence.mapper.IMediaMapper;
import com.matreshka.products_service.internal.repo.IAdvertRepo;
import com.matreshka.products_service.internal.repo.IMediaRepo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class MediaService implements IMediaService {

    private final IMediaRepo mediaRepo;
    private final IAdvertRepo advertRepo;
    private final IMediaMapper mediaMapper;

    @Override
    @Transactional
    public void processMedia(MediaEvent event) {
        AdvertEntity advert = StringUtils.hasText(event.advertId()) ? findAdvert(parseAdvertId(event.advertId())) : null;

        MediaEntity media = mediaRepo.findById(event.id())
                .orElseGet(() -> mediaMapper.toMediaEntity(event));

        media.setCdnUrl(event.cdnUrl());
        media.setMimeType(event.mimeType());
        media.setType(event.type());
        media.setPublishedAt(Optional.ofNullable(event.publishedAt()).orElseGet(LocalDateTime::now));

        // Save first: a video seen for the first time must be persistent before the advert may reference it.
        MediaEntity saved = mediaRepo.save(media);

        if (advert != null) {
            linkToAdvert(saved, advert);
        }

        log.info("Processed media {} for advert {}", saved.getId(), event.advertId());
    }

    private AdvertEntity findAdvert(UUID advertId) {
        return advertRepo.findById(advertId)
                .orElseThrow(() -> new NotFoundException("Товар не найден: " + advertId));
    }

    /** An advert has one video: a newly processed video replaces the previous one. */
    private static void linkToAdvert(MediaEntity media, AdvertEntity advert) {
        MediaEntity current = advert.getVideo();
        if (current != null && !current.getId().equals(media.getId())) {
            current.setAdvert(null);
            log.info("Video {} replaced by {} on advert {}", current.getId(), media.getId(), advert.getId());
        }
        media.setAdvert(advert);
        advert.setVideo(media);
    }

    private static UUID parseAdvertId(String advertId) {
        try {
            return UUID.fromString(advertId);
        } catch (IllegalArgumentException e) {
            log.error("[MediaService] Invalid advert id in MediaEvent: {}", advertId, e);
            throw new NotFoundException("Некорректный id объявления: " + advertId);
        }
    }

    @Override
    @Transactional
    public void deleteMedia(String mediaId) {
        int deleted = mediaRepo.deleteMediaById(mediaId);
        log.info("Deleted {} media record(s) for media {}", deleted, mediaId);
    }
}