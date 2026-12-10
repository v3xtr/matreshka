package com.matreshka.media_service.delivery.http;

import com.matreshka.media_service.application.port.IMediaService;
import com.matreshka.media_service.delivery.broker.dto.MediaDeleteEvent;
import com.matreshka.media_service.delivery.broker.port.IBrokerProducer;
import com.matreshka.media_service.delivery.http.dto.MediaCreateRequestDTO;
import com.matreshka.media_service.delivery.http.dto.MediaResponseDTO;
import com.matreshka.media_service.delivery.http.dto.UploadAbortRequestDTO;
import com.matreshka.media_service.delivery.http.dto.UploadCompleteRequestDTO;
import com.matreshka.media_service.delivery.http.dto.UploadInitRequestDTO;
import com.matreshka.media_service.delivery.http.dto.UploadInitResponseDTO;
import com.matreshka.media_service.internal.domain.MEDIA_TYPE;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.coyote.BadRequestException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/media")
@Slf4j
public class MediaController {

    private final IMediaService mediaService;
    private final IBrokerProducer brokerProducer;

    @PostMapping("/uploads")
    public ResponseEntity<UploadInitResponseDTO> initiateUpload(
            @AuthenticationPrincipal String userId,
            @Valid @RequestBody UploadInitRequestDTO requestDTO
    ) throws BadRequestException {
        return ResponseEntity.status(HttpStatus.CREATED).body(mediaService.initiateUpload(userId, requestDTO));
    }

    @PostMapping("/uploads/complete")
    public ResponseEntity<Void> completeUpload(
            @AuthenticationPrincipal String userId,
            @Valid @RequestBody UploadCompleteRequestDTO requestDTO
    ) throws BadRequestException {
        mediaService.completeUpload(userId, requestDTO);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/uploads/abort")
    public ResponseEntity<Void> abortUpload(
            @AuthenticationPrincipal String userId,
            @Valid @RequestBody UploadAbortRequestDTO requestDTO
    ) {
        mediaService.abortUpload(userId, requestDTO);
        return ResponseEntity.noContent().build();
    }


    @PostMapping("/create")
    public ResponseEntity<List<MediaResponseDTO>> createMedia(
            @RequestBody List<MediaCreateRequestDTO> mediaCreateRequestDTO,
            @AuthenticationPrincipal String userId
    ) throws BadRequestException {
        List<MediaResponseDTO> medias = mediaService.create(mediaCreateRequestDTO, userId);

        List<MediaResponseDTO> videos = medias.stream()
                .filter(m -> m.type() != null && m.type().equalsIgnoreCase(MEDIA_TYPE.VIDEOS.name()))
                .toList();

        if (!videos.isEmpty()) {
            brokerProducer.publishMedia(videos);
            log.info("Published {} video(s) for processing", videos.size());
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(medias);
    }

    @GetMapping("/{type}")
    public ResponseEntity<List<MediaResponseDTO>> getUserMedia(
            @PathVariable String type,
            @AuthenticationPrincipal String userId
    ) throws BadRequestException {
        MEDIA_TYPE mediaType;
        try {
            mediaType = MEDIA_TYPE.valueOf(type.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Некорректный запрос");
        }
        List<MediaResponseDTO> userMedias = mediaService.getUserMediaByType(userId, mediaType);
        return ResponseEntity.status(HttpStatus.OK).body(userMedias);
    }

    @GetMapping("/videos")
    public ResponseEntity<List<MediaResponseDTO>> getVideosByUserId(@RequestParam String userId) {
        List<MediaResponseDTO> videos = mediaService.getUserMediaByType(userId, MEDIA_TYPE.VIDEOS);
        return ResponseEntity.ok(videos);
    }

    @DeleteMapping
    public ResponseEntity<String> delete(
            @AuthenticationPrincipal String userId,
            @RequestParam("s3Key") String s3Key,
            @RequestParam("id") UUID id
    ) {
        log.info("[MediaController] Request to delete s3Key: {}", s3Key);
        mediaService.deleteVideo(userId, s3Key);
        brokerProducer.deleteMedia(new MediaDeleteEvent(id, s3Key));
        return ResponseEntity.status(HttpStatus.OK).body("Вы успешно удалили Медиа");
    }
}
