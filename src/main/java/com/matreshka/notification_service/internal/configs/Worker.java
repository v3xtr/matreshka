package com.matreshka.notification_service.internal.configs;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SimpleAsyncTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
public class Worker {

    @Bean(name = "firebaseExecutor")
    public Executor firebaseExecutor() {
        SimpleAsyncTaskExecutor executor = new SimpleAsyncTaskExecutor("firebase-");
        executor.setVirtualThreads(true);
        return executor;
    }
}
