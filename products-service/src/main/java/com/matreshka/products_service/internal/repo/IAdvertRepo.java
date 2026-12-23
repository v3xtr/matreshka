package com.matreshka.products_service.internal.repo;

import com.matreshka.products_service.internal.infrastructure.persistence.AdvertEntity;
import lombok.NonNull;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface IAdvertRepo extends JpaRepository<AdvertEntity, UUID> {

    @EntityGraph(attributePaths = {"video", "pictures"})
    Optional<AdvertEntity> findById(@NonNull  UUID id);

    @EntityGraph(attributePaths = {"video", "pictures"})
    Optional<AdvertEntity> findByIdAndIsArchivedFalse(UUID id);

    List<AdvertEntity> findAdvertsByUserIdAndIsArchivedFalse(String userId);

    @Query(value = "SELECT * FROM adverts WHERE is_in_elastic = false ORDER BY created_at ASC LIMIT :limit FOR UPDATE SKIP LOCKED", nativeQuery = true)
    List<AdvertEntity> findRecordsToSync(@Param("limit") int limit);

    @Modifying
    @Query(value = "UPDATE adverts SET is_in_elastic = true WHERE id IN :ids", nativeQuery = true)
    void markAsSynced(@Param("ids") List<UUID> ids);

    @Query(value = "SELECT * FROM adverts WHERE is_archived = false AND created_at < :cutoff FOR UPDATE SKIP LOCKED", nativeQuery = true)
    List<AdvertEntity> findExpiredAdverts(@Param("cutoff") LocalDateTime cutoff);

    @Modifying
    @Query(value = "UPDATE adverts SET is_archived = true, is_in_elastic = false, version = version + 1 WHERE id IN :ids", nativeQuery = true)
    void markAsArchived(@Param("ids") List<UUID> ids);

}
