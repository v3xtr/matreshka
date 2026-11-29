package com.matreshka.feed_service.internal.repo;

import com.matreshka.feed_service.internal.infrastructure.persistence.LikeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface ILikeRepo extends JpaRepository<LikeEntity, UUID> {

    @Modifying
    @Query(nativeQuery = true, value =
            "INSERT INTO video_likes (id, user_id, video_id, created_at) VALUES (:id, :userId, :videoId, now()) " +
            "ON CONFLICT (user_id, video_id) DO NOTHING")
    int insertIfAbsent(@Param("id") UUID id, @Param("userId") String userId, @Param("videoId") UUID videoId);

    @Modifying
    @Query("DELETE FROM LikeEntity l WHERE l.user.id = :userId AND l.video.id = :videoId")
    int deleteByUserIdAndVideoId(@Param("userId") String userId, @Param("videoId") UUID videoId);
}
