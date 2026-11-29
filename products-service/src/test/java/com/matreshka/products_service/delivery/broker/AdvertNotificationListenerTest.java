package com.matreshka.products_service.delivery.broker;

import com.matreshka.products_service.delivery.broker.dto.AdvertNotificationEvent;
import com.matreshka.products_service.delivery.broker.port.IBrokerProducer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringJUnitConfig(AdvertNotificationListenerTest.Config.class)
class AdvertNotificationListenerTest {

    @Configuration
    @EnableTransactionManagement
    static class Config {
        @Bean
        DataSource dataSource() {
            return new EmbeddedDatabaseBuilder().setType(EmbeddedDatabaseType.H2).generateUniqueName(true).build();
        }

        @Bean
        PlatformTransactionManager transactionManager(DataSource dataSource) {
            return new DataSourceTransactionManager(dataSource);
        }

        @Bean
        IBrokerProducer brokerProducer() {
            return mock(IBrokerProducer.class);
        }

        @Bean
        AdvertNotificationListener advertNotificationListener(IBrokerProducer brokerProducer) {
            return new AdvertNotificationListener(brokerProducer);
        }
    }

    @Autowired ApplicationEventPublisher publisher;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired IBrokerProducer brokerProducer;

    private final AdvertNotificationEvent event =
            new AdvertNotificationEvent("n1", "user-1", "Ваше объявление \"Bike\" опубликовано", LocalDateTime.now());

    @BeforeEach
    void reset() {
        clearInvocations(brokerProducer);
        doNothing().when(brokerProducer).publishAdvertNotification(any());
    }

    @Test
    void sendsOnlyAfterCommit() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            publisher.publishEvent(event);
            verifyNoInteractions(brokerProducer);
        });

        verify(brokerProducer).publishAdvertNotification(event);
    }

    @Test
    void doesNotSendWhenTransactionRollsBack() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            publisher.publishEvent(event);
            status.setRollbackOnly();
        });

        verifyNoInteractions(brokerProducer);
    }

    @Test
    void brokerFailureIsSwallowed() {
        doThrow(new IllegalStateException("kafka down")).when(brokerProducer).publishAdvertNotification(any());

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> publisher.publishEvent(event));

        verify(brokerProducer).publishAdvertNotification(event);
    }
}
