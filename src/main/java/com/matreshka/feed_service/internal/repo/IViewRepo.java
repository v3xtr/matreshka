package com.matreshka.feed_service.internal.repo;

import com.matreshka.feed_service.internal.infrastructure.persistence.ViewEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.UUID;

@Repository
public interface IViewRepo extends JpaRepository<ViewEntity, Long> {

    @Modifying
    @Query(nativeQuery = true, value =
            "INSERT INTO views (id, user_id, video_id, viewed_at) VALUES (:id, :userId, :videoId, :viewedAt) " +
            "ON CONFLICT (user_id, video_id) DO NOTHING")
    int insertIfAbsent(@Param("id") UUID id, @Param("userId") String userId, @Param("videoId") UUID videoId,
                       @Param("viewedAt") LocalDateTime viewedAt);
}
