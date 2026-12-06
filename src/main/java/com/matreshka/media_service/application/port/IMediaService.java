package com.matreshka.media_service.application.port;

import com.matreshka.media_service.delivery.broker.dto.MediaDeleteEvent;
import com.matreshka.media_service.delivery.http.dto.MediaCreateRequestDTO;
import com.matreshka.media_service.delivery.http.dto.MediaResponseDTO;
import com.matreshka.media_service.delivery.http.dto.UploadAbortRequestDTO;
import com.matreshka.media_service.delivery.http.dto.UploadCompleteRequestDTO;
import com.matreshka.media_service.delivery.http.dto.UploadInitRequestDTO;
import com.matreshka.media_service.delivery.http.dto.UploadInitResponseDTO;
import com.matreshka.media_service.internal.domain.MEDIA_TYPE;
import org.apache.coyote.BadRequestException;

import java.util.List;

public interface IMediaService {
    UploadInitResponseDTO initiateUpload(String userId, UploadInitRequestDTO dto) throws BadRequestException;

    void completeUpload(String userId, UploadCompleteRequestDTO dto) throws BadRequestException;

    void abortUpload(String userId, UploadAbortRequestDTO dto);

    List<MediaResponseDTO> create(List<MediaCreateRequestDTO> dtos, String userId) throws BadRequestException;

    List<MediaResponseDTO> getUserMediaByType(String userId, MEDIA_TYPE type);

    void deleteVideo(MediaDeleteEvent dto);

    void deleteVideo(String userId, String s3Key);
}
