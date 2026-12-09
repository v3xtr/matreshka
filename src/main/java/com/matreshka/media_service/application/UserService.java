package com.matreshka.media_service.application;

import com.matreshka.media_service.application.port.IUserService;
import com.matreshka.media_service.internal.infrastructure.persistence.UserEntity;
import com.matreshka.media_service.internal.repo.IUserRepo;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
@Slf4j
public class UserService implements IUserService {

    private final IUserRepo userRepo;

    @Transactional
    public void processUser(String id) {
        log.info("processing user registered event, {}", id);
        if (userRepo.existsById(id)) {
            log.info("User {} already exists, skipping", id);
            return;
        }
        UserEntity entity = new UserEntity();
        entity.setId(id);
        userRepo.save(entity);
    }
}
