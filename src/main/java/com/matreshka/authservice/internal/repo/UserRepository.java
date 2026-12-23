package com.matreshka.authservice.internal.repo;

import com.matreshka.authservice.internal.infrastructure.persistence.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<UserEntity, String> {
    Optional<UserEntity> findByEmailIgnoreCase(String email);
    Optional<UserEntity> findByPhone(String phone);

    @Modifying
    @Query("UPDATE UserEntity u SET u.emailVerified = true, u.verified = u.phoneVerified WHERE u.id = :id")
    int markEmailVerified(@Param("id") String id);

    @Modifying
    @Query("UPDATE UserEntity u SET u.phoneVerified = true, u.verified = u.emailVerified WHERE u.id = :id")
    int markPhoneVerified(@Param("id") String id);
}
