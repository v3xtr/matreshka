package com.matreshka.media_service.application;

import com.matreshka.media_service.application.port.IS3Service;
import com.matreshka.media_service.application.port.IVideoProcessingSaga;
import com.matreshka.media_service.delivery.broker.dto.MediaNotificationEvent;
import com.matreshka.media_service.delivery.broker.port.IBrokerProducer;
import com.matreshka.media_service.internal.repo.IMediaRepo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Choreography saga for video processing (media-service → video-converter-worker → media-service).
 *
 * <pre>
 * create (PROCESSING) ──media-processor-process──▶ worker
 *        ◀──media-processor-result── success ──▶ READY
 *        ◀──media-processor-error─── failure ──▶ FAILED + compensation
 *        no answer within the timeout (worker crash, lost event) ──▶ FAILED + compensation
 * </pre>
 *
 * Compensation deletes the uploaded source object from S3 and tells the owner that processing failed.
 * products-service and feed-service act only on success events, so a failed video leaves nothing to undo there.
 * State changes are conditional updates, so redelivered events and concurrent replicas are safe.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VideoProcessingSaga implements IVideoProcessingSaga {

    private static final String FAILURE_MESSAGE = "Не удалось обработать видео «%s». Попробуйте загрузить его ещё раз";

    private final IMediaRepo mediaRepo;
    private final IS3Service s3Service;
    private final IBrokerProducer brokerProducer;
    private final TransactionTemplate transactionTemplate;

    @Override
    public void onProcessed(String mediaId) {
        UUID id = parseId(mediaId);
        if (id == null) {
            return;
        }

        Integer updated = transactionTemplate.execute(status -> mediaRepo.markReadyIfProcessing(id, LocalDateTime.now()));

        if (updated != null && updated > 0) {
            log.info("Video processing saga completed: media {} is READY", id);
        } else {
            log.debug("Ignoring success event for media {}: not in PROCESSING state", id);
        }
    }

    @Override
    public void onFailed(String mediaId, String reason) {
        UUID id = parseId(mediaId);
        if (id == null) {
            return;
        }
        compensate(id, "worker reported failure: " + reason);
    }

    @Override
    public int failTimedOut(Duration timeout, int batchSize) {
        List<UUID> stuck = mediaRepo.findProcessingCreatedBefore(LocalDateTime.now().minus(timeout), Limit.of(batchSize));
        stuck.forEach(id -> compensate(id, "no processing result within " + timeout));
        return stuck.size();
    }

    private void compensate(UUID id, String reason) {
        Optional<FailedMedia> failed = transactionTemplate.execute(status -> {
            if (mediaRepo.markFailedIfProcessing(id, LocalDateTime.now()) == 0) {
                return Optional.<FailedMedia>empty();
            }
            return mediaRepo.findById(id)
                    .map(media -> new FailedMedia(media.getS3Key(), media.getUser().getId(), media.getTitle()));
        });

        if (failed == null || failed.isEmpty()) {
            log.debug("Skipping compensation for media {}: not in PROCESSING state", id);
            return;
        }

        FailedMedia media = failed.get();
        log.warn("Video processing saga failed for media {} ({}), compensating", id, reason);

        try {
            s3Service.deleteObject(media.s3Key());
        } catch (RuntimeException e) {
            log.error("Compensation: failed to delete source object {} of media {}", media.s3Key(), id, e);
        }

        try {
            brokerProducer.publishNotification(new MediaNotificationEvent(
                    UUID.randomUUID().toString(),
                    media.userId(),
                    FAILURE_MESSAGE.formatted(media.title() != null ? media.title() : ""),
                    LocalDateTime.now()
            ));
        } catch (RuntimeException e) {
            log.error("Compensation: failed to notify user {} about media {}", media.userId(), id, e);
        }
    }

    private static UUID parseId(String mediaId) {
        try {
            return UUID.fromString(mediaId);
        } catch (IllegalArgumentException | NullPointerException e) {
            log.warn("Ignoring video processing event with invalid media id: {}", mediaId);
            return null;
        }
    }

    private record FailedMedia(String s3Key, String userId, String title) {
    }
}
