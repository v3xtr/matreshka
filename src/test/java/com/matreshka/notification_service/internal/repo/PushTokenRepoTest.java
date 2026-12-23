package com.matreshka.notification_service.internal.repo;

import com.matreshka.notification_service.internal.infrastructure.persistence.persistence.PushTokenEntity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PushTokenRepoTest {

    @Autowired
    private IPushTokenRepo pushTokenRepo;

    @Test
    void deleteByUserIdAndTokenWorksWithoutCallerTransaction() {
        pushTokenRepo.save(PushTokenEntity.builder().userId("u1").token("tok").build());
        pushTokenRepo.save(PushTokenEntity.builder().userId("u2").token("tok2").build());

        pushTokenRepo.deleteByUserIdAndToken("u1", "tok");

        assertThat(pushTokenRepo.findByUserId("u1")).isEmpty();
        assertThat(pushTokenRepo.findByUserId("u2")).isPresent();
        pushTokenRepo.deleteAll();
    }

    @Test
    void staleTokenDeleteKeepsTokenRegisteredMeanwhile() {
        pushTokenRepo.save(PushTokenEntity.builder().userId("u1").token("new").build());

        pushTokenRepo.deleteByUserIdAndToken("u1", "old");

        assertThat(pushTokenRepo.findByUserId("u1")).map(PushTokenEntity::getToken).contains("new");
        pushTokenRepo.deleteAll();
    }
}
