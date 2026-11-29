package com.matreshka.media_service.application;

import com.matreshka.media_service.application.port.IMediaService;
import com.matreshka.media_service.application.port.IS3Service;
import com.matreshka.media_service.delivery.broker.dto.MediaDeleteEvent;
import com.matreshka.media_service.delivery.http.dto.MediaCreateRequestDTO;
import com.matreshka.media_service.delivery.http.dto.MediaResponseDTO;
import com.matreshka.media_service.delivery.http.dto.PresignedUrlRequestDTO;
import com.matreshka.media_service.delivery.http.dto.PresignedUrlResponseDTO;
import com.matreshka.media_service.internal.domain.MEDIA_TYPE;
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
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class MediaService implements IMediaService {

    private final IS3Service s3Service;
    private final IMediaRepo mediaRepo;
    private final IMediaMapper mediaMapper;
    private final IUserRepo userRepo;

    @Override
    public PresignedUrlResponseDTO generatePresignedUrl(String userId, PresignedUrlRequestDTO dto) {
        String type = dto.type();

        String fileExtension = (type != null && type.contains("/"))
                ? type.split("/")[1]
                : "bin";

        String folder;
        
        if (type != null && type.contains("review")) {
            folder = "review_photo";
        } else if (type != null && type.startsWith("video")) {
            folder = "videos";
        } else {
            folder = "photos";
        }

        return formPresignedUrl(userId, folder, fileExtension, type);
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
                        return entity;
                    })
                    .toList();

            log.info("Final check: first entity s3Key is {}", mediaEntities.getFirst());

            List<MediaEntity> saved = mediaRepo.saveAll(mediaEntities);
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
    public void deleteVideo(String s3Key){
        try{
            mediaRepo.deleteByS3Key(s3Key);
        }catch (Exception e){
            log.error("Error deleting video", e);
            throw new RuntimeException("Внутренняя ошибка сервера", e);
        }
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


    private PresignedUrlResponseDTO formPresignedUrl(String userId, String folder, String fileExtension, String type){

        String s3Key = String.format("%s/%s/%s.%s", userId, folder, UUID.randomUUID(), fileExtension);

        String url = s3Service.generatePresignedPutUrl(s3Key);

        log.info("Generated Presigned URL for user {}. Key: {}, Content-Type (excluded from signature): {}",
                userId, s3Key, type);

        return new PresignedUrlResponseDTO(url, s3Key);
    }

}