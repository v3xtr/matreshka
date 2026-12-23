package com.matreshka.feed_service.internal.repo;

import com.matreshka.feed_service.internal.infrastructure.persistence.FavoriteVideo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface IFavoriteVideoRepo extends JpaRepository<FavoriteVideo, String> {
    Optional<FavoriteVideo> findByUserIdAndVideoId(String userId, UUID videoId);
    void deleteByUserIdAndVideoId(String userId, UUID videoId);
    boolean existsByUserIdAndVideoId(String userId, UUID mediaId);

    @Modifying
    @Query(nativeQuery = true, value =
            "INSERT INTO favorite_videos (id, user_id, video_id, is_favorite) VALUES (:id, :userId, :videoId, true) " +
            "ON CONFLICT (user_id, video_id) DO NOTHING")
    int insertIfAbsent(@Param("id") UUID id, @Param("userId") String userId, @Param("videoId") UUID videoId);
}
