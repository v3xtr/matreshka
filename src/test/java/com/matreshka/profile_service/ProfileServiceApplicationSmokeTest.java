package com.matreshka.profile_service;

import com.matreshka.profile_service.delivery.http.ProfileController;
import com.matreshka.profile_service.application.port.IReviewService;
import com.matreshka.profile_service.delivery.http.dto.ReviewRequestDTO;
import com.matreshka.profile_service.internal.infrastructure.persistence.UserEntity;
import com.matreshka.profile_service.internal.repo.IUserRepo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "jwt.access.token.secret=test-secret-test-secret-test-secret-0123456789",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@Testcontainers(disabledWithoutDocker = true)
class ProfileServiceApplicationSmokeTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Container
    @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka-native:3.8.0");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.stream.kafka.binder.brokers", kafka::getBootstrapServers);
    }

    @Autowired
    private ApplicationContext context;

    @Autowired
    private IReviewService reviewService;

    @Autowired
    private IUserRepo userRepo;

    @Test
    void contextStartsAgainstRealInfrastructure() {
        assertThat(context.getBean(ProfileController.class)).isNotNull();
    }

    @Test
    void concurrentReviewsAreAllCountedInRating() throws Exception {
        userRepo.save(UserEntity.builder().id("rated-user").name("Rated").build());
        int reviews = 20;
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService pool = Executors.newFixedThreadPool(reviews)) {
            List<Future<?>> results = new ArrayList<>();
            for (int i = 0; i < reviews; i++) {
                String author = "author-" + i;
                int rating = i % 2 == 0 ? 5 : 3;
                results.add(pool.submit(() -> {
                    start.await();
                    reviewService.createReview(new ReviewRequestDTO("rated-user", author, rating, "ok"));
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> result : results) {
                result.get(30, TimeUnit.SECONDS);
            }
        }

        UserEntity rated = userRepo.findById("rated-user").orElseThrow();
        assertThat(rated.getRatingsCount()).isEqualTo(reviews);
        assertThat(rated.getRating()).isBetween(3.8, 4.2);
    }
}
