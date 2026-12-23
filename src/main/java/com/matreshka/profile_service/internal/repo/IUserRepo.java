package com.matreshka.profile_service.internal.repo;

import com.matreshka.profile_service.internal.infrastructure.persistence.UserEntity;
import lombok.NonNull;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.stereotype.Repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;

@Repository
public interface IUserRepo extends JpaRepository<UserEntity, String> {

    @EntityGraph(attributePaths = {"employeeEntities"})
    Optional<UserEntity> findWithEmployeesById(String id);

    @NonNull
    Optional<UserEntity> findById(@NonNull String userId);

    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE users
            SET rating        = ROUND(CAST((COALESCE(rating, 5.0) * COALESCE(ratings_count, 0) + :ratingValue)
                                      / (COALESCE(ratings_count, 0) + 1) AS numeric), 1),
                ratings_count = COALESCE(ratings_count, 0) + 1
            WHERE id = :userId""")
    int addRating(@Param("userId") String userId, @Param("ratingValue") int ratingValue);
}