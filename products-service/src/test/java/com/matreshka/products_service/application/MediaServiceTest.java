package com.matreshka.products_service.application;

import com.matreshka.products_service.delivery.broker.dto.MediaEvent;
import com.matreshka.products_service.internal.infrastructure.exception.NotFoundException;
import com.matreshka.products_service.internal.infrastructure.persistence.AdvertEntity;
import com.matreshka.products_service.internal.infrastructure.persistence.MediaEntity;
import com.matreshka.products_service.internal.infrastructure.persistence.mapper.IMediaMapper;
import com.matreshka.products_service.internal.repo.IAdvertRepo;
import com.matreshka.products_service.internal.repo.IMediaRepo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MediaServiceTest {

    @Mock IMediaRepo mediaRepo;
    @Mock IAdvertRepo advertRepo;
    @Mock IMediaMapper mediaMapper;
    @InjectMocks MediaService service;

    private final LocalDateTime publishedAt = LocalDateTime.now();

    private MediaEvent event(String advertId) {
        return new MediaEvent("m1", "f.mp4", "key", "url", "cdn", "thumb", "VIDEO", "video/mp4", "u1", advertId, publishedAt, publishedAt);
    }

    @Test
    void updatesExistingMediaAndKeepsItsAdvert() {
        AdvertEntity advert = new AdvertEntity();
        MediaEntity media = MediaEntity.builder().id("m1").advert(advert).build();
        when(mediaRepo.findById("m1")).thenReturn(Optional.of(media));

        service.processMedia(event(null));

        assertThat(media.getCdnUrl()).isEqualTo("cdn");
        assertThat(media.getMimeType()).isEqualTo("video/mp4");
        assertThat(media.getType()).isEqualTo("VIDEO");
        assertThat(media.getPublishedAt()).isEqualTo(publishedAt);
        assertThat(media.getAdvert()).isSameAs(advert);
        verify(mediaRepo).save(media);
        verifyNoInteractions(mediaMapper, advertRepo);
    }

    @Test
    void createsMissingMediaAndLinksAdvert() {
        UUID advertId = UUID.randomUUID();
        AdvertEntity advert = new AdvertEntity();
        MediaEntity media = new MediaEntity();
        MediaEvent event = event(advertId.toString());
        when(mediaRepo.findById("m1")).thenReturn(Optional.empty());
        when(mediaMapper.toMediaEntity(event)).thenReturn(media);
        when(advertRepo.findById(advertId)).thenReturn(Optional.of(advert));

        service.processMedia(event);

        assertThat(media.getAdvert()).isSameAs(advert);
        verify(mediaRepo).save(media);
    }

    @Test
    void invalidAdvertIdIsRejectedWithoutSaving() {
        when(mediaRepo.findById("m1")).thenReturn(Optional.of(new MediaEntity()));

        assertThatThrownBy(() -> service.processMedia(event("not-a-uuid"))).isInstanceOf(NotFoundException.class);
        verify(mediaRepo, never()).save(any());
    }

    @Test
    void unknownAdvertIsRejectedWithoutSaving() {
        UUID advertId = UUID.randomUUID();
        when(mediaRepo.findById("m1")).thenReturn(Optional.of(new MediaEntity()));
        when(advertRepo.findById(advertId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.processMedia(event(advertId.toString()))).isInstanceOf(NotFoundException.class);
        verify(mediaRepo, never()).save(any());
    }

    @Test
    void deleteMediaDeletesById() {
        service.deleteMedia("media-1");

        verify(mediaRepo).deleteMediaById("media-1");
    }
}
