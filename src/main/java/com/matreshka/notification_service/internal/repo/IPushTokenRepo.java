package com.matreshka.notification_service.internal.repo;

import com.matreshka.notification_service.internal.infrastructure.persistence.persistence.PushTokenEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

public interface IPushTokenRepo extends JpaRepository<PushTokenEntity, UUID> {

    Optional<PushTokenEntity> findByUserId(String userId);

    @Transactional
    void deleteByUserIdAndToken(String userId, String token);

    @Modifying
    @Transactional
    @Query(nativeQuery = true, value =
            "INSERT INTO push_tokens (id, user_id, token) VALUES (gen_random_uuid(), :userId, :token) " +
            "ON CONFLICT (user_id) DO UPDATE SET token = EXCLUDED.token")
    void upsert(@Param("userId") String userId, @Param("token") String token);
}
