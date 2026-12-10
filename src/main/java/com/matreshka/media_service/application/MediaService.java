package com.matreshka.media_service.application;

import com.matreshka.media_service.application.port.IMediaService;
import com.matreshka.media_service.application.port.IS3Service;
import com.matreshka.media_service.delivery.broker.dto.MediaDeleteEvent;
import com.matreshka.media_service.delivery.http.dto.CompletedPartDTO;
import com.matreshka.media_service.delivery.http.dto.MediaCreateRequestDTO;
import com.matreshka.media_service.delivery.http.dto.MediaResponseDTO;
import com.matreshka.media_service.delivery.http.dto.UploadAbortRequestDTO;
import com.matreshka.media_service.delivery.http.dto.UploadCompleteRequestDTO;
import com.matreshka.media_service.delivery.http.dto.UploadInitRequestDTO;
import com.matreshka.media_service.delivery.http.dto.UploadInitResponseDTO;
import com.matreshka.media_service.delivery.http.dto.UploadPartUrlDTO;
import com.matreshka.media_service.internal.domain.MEDIA_TYPE;
import com.matreshka.media_service.internal.domain.MediaStatus;
import com.matreshka.media_service.internal.infrastructure.exception.ForbiddenException;
import com.matreshka.media_service.internal.infrastructure.persistence.MediaEntity;
import com.matreshka.media_service.internal.infrastructure.persistence.UserEntity;
import com.matreshka.media_service.internal.infrastructure.persistence.mapper.IMediaMapper;
import com.matreshka.media_service.internal.repo.IMediaRepo;
import com.matreshka.media_service.internal.repo.IUserRepo;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.coyote.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

@Service
@RequiredArgsConstructor
@Slf4j
public class MediaService implements IMediaService {

    private final IS3Service s3Service;
    private final IMediaRepo mediaRepo;
    private final IMediaMapper mediaMapper;
    private final IUserRepo userRepo;

    @Value("${media.upload.part-size}")
    private long partSize;

    @Value("${media.upload.max-size}")
    private long maxSize;

    @Override
    public UploadInitResponseDTO initiateUpload(String userId, UploadInitRequestDTO dto) throws BadRequestException {
        if (dto.size() > maxSize) {
            throw new BadRequestException("Файл слишком большой");
        }

        String type = dto.type();
        String extension = type.contains("/") ? type.substring(type.indexOf('/') + 1) : "bin";
        String folder = type.contains("review") ? "review_photo" : type.startsWith("video") ? "videos" : "photos";
        String s3Key = String.format("%s/%s/%s.%s", userId, folder, UUID.randomUUID(), extension);

        String uploadId = s3Service.createMultipartUpload(s3Key, type);
        int partCount = (int) Math.max(1, (dto.size() + partSize - 1) / partSize);
        List<UploadPartUrlDTO> parts = IntStream.rangeClosed(1, partCount)
                .mapToObj(partNumber -> new UploadPartUrlDTO(partNumber, s3Service.presignUploadPart(s3Key, uploadId, partNumber)))
                .toList();

        log.info("Started multipart upload for user {}: key {}, {} parts", userId, s3Key, partCount);
        return new UploadInitResponseDTO(uploadId, s3Key, partSize, parts);
    }

    @Override
    public void completeUpload(String userId, UploadCompleteRequestDTO dto) throws BadRequestException {
        requireOwnedKey(userId, dto.s3Key());

        long distinct = dto.parts().stream().mapToInt(CompletedPartDTO::partNumber).distinct().count();
        if (distinct != dto.parts().size()) {
            throw new BadRequestException("Некорректный запрос");
        }

        s3Service.completeMultipartUpload(dto.s3Key(), dto.uploadId(), dto.parts());
        log.info("Completed multipart upload for user {}: key {}", userId, dto.s3Key());
    }

    @Override
    public void abortUpload(String userId, UploadAbortRequestDTO dto) {
        requireOwnedKey(userId, dto.s3Key());
        s3Service.abortMultipartUpload(dto.s3Key(), dto.uploadId());
        log.info("Aborted multipart upload for user {}: key {}", userId, dto.s3Key());
    }

    @Override
    @Transactional
    public List<MediaResponseDTO> create(List<MediaCreateRequestDTO> dtos, String userId) throws BadRequestException {
        if (dtos.isEmpty()) {
            log.info("No media to create dto is empty");
            throw new BadRequestException("Медиа для создания не передано");
        }

        if (dtos.stream().anyMatch(dto -> !dto.s3Key().startsWith(userId + "/"))) {
            throw new BadRequestException("Недопустимый ключ файла");
        }

        try {
            UserEntity user = userRepo.findById(userId)
                    .orElseGet(() -> userRepo.save(new UserEntity(userId, null)));

            List<MediaEntity> mediaEntities = dtos.stream()
                    .map(dto -> {
                        MediaEntity entity = mediaMapper.toEntity(dto);
                        entity.setFileName(UUID.randomUUID().toString());
                        entity.setUser(user);
                        entity.setS3Key(dto.s3Key());
                        entity.setCdnUrl(s3Service.publicUrl(dto.s3Key()));
                        entity.setPublishedAt(LocalDateTime.now());
                        entity.setStatus(needsConversion(entity) ? MediaStatus.PROCESSING : MediaStatus.READY);
                        return entity;
                    })
                    .toList();

            List<MediaEntity> saved = mediaRepo.saveAll(mediaEntities);
            log.info("User {} registered {} media item(s): {}", userId, saved.size(),
                    saved.stream().map(media -> media.getId() + " (" + media.getStatus() + ")").toList());
            return saved.stream().map(mediaMapper::toResponseDTO).toList();
        } catch (Exception e) {
            log.error("DB Error: {}", e.getMessage(), e);
            throw new RuntimeException("Внутренняя ошибка сервера", e);
        }
    }

    @Override
    @Transactional
    public List<MediaResponseDTO> getUserMediaByType(String userId, MEDIA_TYPE type) {
        return mediaRepo.findAllByParams(type, userId).stream()
                .map(mediaMapper::toResponseDTO)
                .toList();
    }


    @Override
    @Transactional
    public void deleteVideo(String userId, String s3Key) {
        requireOwnedKey(userId, s3Key);
        mediaRepo.findByS3Key(s3Key)
                .filter(media -> media.getUser() != null && !userId.equals(media.getUser().getId()))
                .ifPresent(media -> {
                    throw new ForbiddenException("Доступ запрещён");
                });
        mediaRepo.deleteByS3Key(s3Key);
        log.info("User {} deleted media {}", userId, s3Key);
    }

    @Override
    @Transactional
    public void deleteVideo(MediaDeleteEvent dto) {
        try {
            Optional<MediaEntity> videoEntity = Optional.ofNullable(dto.id())
                    .flatMap(mediaRepo::findById)
                    .or(() -> Optional.ofNullable(dto.s3Key()).flatMap(mediaRepo::findByS3Key));
            videoEntity.ifPresent(mediaRepo::delete);

            String s3Key = videoEntity.map(MediaEntity::getS3Key).orElse(dto.s3Key());
            if (s3Key == null) {
                throw new EntityNotFoundException("Видео не найдено");
            }

            s3Service.deleteObject(s3Key);
            log.info("Deleted from S3: {}", s3Key);
        } catch (Exception e) {
            log.error("Error deleting video", e);
            throw new RuntimeException("Не удалось удалить видео", e);
        }
    }


    // Must match BrokerProducer.publishMedia: these are the videos sent to video-converter-worker.
    private static boolean needsConversion(MediaEntity entity) {
        return entity.getType() == MEDIA_TYPE.VIDEOS && !"mp4".equals(entity.getFileExtension());
    }

    private void requireOwnedKey(String userId, String s3Key) {
        if (!s3Key.startsWith(userId + "/")) {
            throw new ForbiddenException("Доступ запрещён");
        }
    }

}