package com.matreshka.media_service.internal.repo;

import com.matreshka.media_service.internal.domain.MEDIA_TYPE;
import com.matreshka.media_service.internal.infrastructure.persistence.MediaEntity;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface IMediaRepo extends JpaRepository<MediaEntity, UUID> {

    @Query("SELECT m FROM MediaEntity m WHERE m.type = :type AND m.user.id = :userId " +
            "AND m.status <> com.matreshka.media_service.internal.domain.MediaStatus.FAILED")
    List<MediaEntity> findAllByParams(@Param("type") MEDIA_TYPE type, @Param("userId") String userId);

    Optional<MediaEntity> findByS3Key(String s3Key);

    void deleteByS3Key(String s3Key);

    // Saga transitions are conditional updates: only the first caller wins, so Kafka redeliveries,
    // the timeout sweeper and several replicas never compensate the same media twice.
    // A late success after a timeout still wins: the converted video exists and other services already show it.
    @Modifying
    @Query("UPDATE MediaEntity m SET m.status = com.matreshka.media_service.internal.domain.MediaStatus.READY, " +
            "m.s3Key = :s3Key, m.cdnUrl = :cdnUrl, m.fileExtension = 'mp4', m.mimeType = 'video/mp4', m.processedAt = :now " +
            "WHERE m.id = :id AND m.status <> com.matreshka.media_service.internal.domain.MediaStatus.READY")
    int completeProcessing(@Param("id") UUID id, @Param("s3Key") String s3Key, @Param("cdnUrl") String cdnUrl,
                           @Param("now") LocalDateTime now);

    @Modifying
    @Query("UPDATE MediaEntity m SET m.status = com.matreshka.media_service.internal.domain.MediaStatus.FAILED, m.processedAt = :now " +
            "WHERE m.id = :id AND m.status = com.matreshka.media_service.internal.domain.MediaStatus.PROCESSING")
    int markFailedIfProcessing(@Param("id") UUID id, @Param("now") LocalDateTime now);

    @Query("SELECT m.id FROM MediaEntity m WHERE m.status = com.matreshka.media_service.internal.domain.MediaStatus.PROCESSING AND m.createdAt < :before")
    List<UUID> findProcessingCreatedBefore(@Param("before") LocalDateTime before, Limit limit);
}
