package com.matreshka.media_service.application;

import com.matreshka.media_service.application.port.IS3Service;
import com.matreshka.media_service.delivery.broker.dto.MediaNotificationEvent;
import com.matreshka.media_service.delivery.broker.port.IBrokerProducer;
import com.matreshka.media_service.internal.domain.MediaStatus;
import com.matreshka.media_service.internal.infrastructure.persistence.MediaEntity;
import com.matreshka.media_service.internal.infrastructure.persistence.UserEntity;
import com.matreshka.media_service.internal.repo.IMediaRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Limit;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class VideoProcessingSagaTest {

    private final IMediaRepo mediaRepo = mock(IMediaRepo.class);
    private final IS3Service s3Service = mock(IS3Service.class);
    private final IBrokerProducer brokerProducer = mock(IBrokerProducer.class);
    private VideoProcessingSaga saga;

    private final UUID id = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        TransactionTemplate tx = new TransactionTemplate(mock(PlatformTransactionManager.class));
        saga = new VideoProcessingSaga(mediaRepo, s3Service, brokerProducer, tx);
    }

    private MediaEntity media() {
        MediaEntity media = new MediaEntity();
        media.setId(id);
        media.setS3Key("u1/videos/a.mov");
        media.setTitle("Мой ролик");
        media.setUser(new UserEntity("u1", null));
        return media;
    }

    @Test
    void successAdoptsConvertedFileAndDeletesOriginalUpload() {
        MediaEntity media = media();
        media.setStatus(MediaStatus.PROCESSING);
        when(mediaRepo.findById(id)).thenReturn(Optional.of(media));
        when(mediaRepo.completeProcessing(eq(id), eq("u1/videos/c.mp4"), eq("https://s3/c.mp4"), any())).thenReturn(1);

        saga.onProcessed(id.toString(), "u1/videos/c.mp4", "https://s3/c.mp4");

        verify(s3Service).deleteObject("u1/videos/a.mov");
        verifyNoInteractions(brokerProducer);
    }

    @Test
    void lateSuccessAfterTimeoutStillCompletesTheVideo() {
        MediaEntity media = media();
        media.setStatus(MediaStatus.FAILED);
        when(mediaRepo.findById(id)).thenReturn(Optional.of(media));
        when(mediaRepo.completeProcessing(eq(id), any(), any(), any())).thenReturn(1);

        saga.onProcessed(id.toString(), "u1/videos/c.mp4", "https://s3/c.mp4");

        verify(mediaRepo).completeProcessing(eq(id), eq("u1/videos/c.mp4"), eq("https://s3/c.mp4"), any(LocalDateTime.class));
    }

    @Test
    void successForReadyMediaIsIgnored() {
        MediaEntity media = media();
        media.setStatus(MediaStatus.READY);
        when(mediaRepo.findById(id)).thenReturn(Optional.of(media));

        saga.onProcessed(id.toString(), "u1/videos/a.mov", "https://s3/a.mov");

        verify(mediaRepo, never()).completeProcessing(any(), any(), any(), any());
        verifyNoInteractions(s3Service, brokerProducer);
    }

    @Test
    void successWithoutProcessedFileIsIgnored() {
        saga.onProcessed(id.toString(), null, null);

        verifyNoInteractions(mediaRepo, s3Service, brokerProducer);
    }

    @Test
    void failureMarksFailedDeletesSourceAndNotifiesOwner() {
        when(mediaRepo.markFailedIfProcessing(eq(id), any())).thenReturn(1);
        when(mediaRepo.findById(id)).thenReturn(Optional.of(media()));

        saga.onFailed(id.toString(), "ffmpeg exited with 1");

        verify(s3Service).deleteObject("u1/videos/a.mov");
        ArgumentCaptor<MediaNotificationEvent> notification = ArgumentCaptor.forClass(MediaNotificationEvent.class);
        verify(brokerProducer).publishNotification(notification.capture());
        assertThat(notification.getValue().receiverId()).isEqualTo("u1");
        assertThat(notification.getValue().message()).isEqualTo("Не удалось обработать видео «Мой ролик». Попробуйте загрузить его ещё раз");
        assertThat(notification.getValue().message()).doesNotContain("ffmpeg");
    }

    @Test
    void redeliveredFailureIsNotCompensatedTwice() {
        when(mediaRepo.markFailedIfProcessing(eq(id), any())).thenReturn(0);

        saga.onFailed(id.toString(), "boom");

        verifyNoInteractions(s3Service, brokerProducer);
    }

    @Test
    void notificationIsSentEvenIfSourceDeletionFails() {
        when(mediaRepo.markFailedIfProcessing(eq(id), any())).thenReturn(1);
        when(mediaRepo.findById(id)).thenReturn(Optional.of(media()));
        doThrow(new RuntimeException("s3 down")).when(s3Service).deleteObject(any());

        saga.onFailed(id.toString(), "boom");

        verify(brokerProducer).publishNotification(any());
    }

    @Test
    void timedOutVideosAreCompensated() {
        when(mediaRepo.findProcessingCreatedBefore(any(), eq(Limit.of(50)))).thenReturn(List.of(id));
        when(mediaRepo.markFailedIfProcessing(eq(id), any())).thenReturn(1);
        when(mediaRepo.findById(id)).thenReturn(Optional.of(media()));

        int failed = saga.failTimedOut(Duration.ofHours(2), 50);

        assertThat(failed).isEqualTo(1);
        verify(s3Service).deleteObject("u1/videos/a.mov");
        verify(brokerProducer).publishNotification(any());
    }

    @Test
    void invalidMediaIdIsIgnored() {
        saga.onProcessed("not-a-uuid", "k", "u");
        saga.onFailed(null, "boom");

        verifyNoInteractions(mediaRepo, s3Service, brokerProducer);
    }
}
