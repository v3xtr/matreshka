package com.matreshka.video_converter_worker.internal.logging;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.cloud.stream.binder.test.InputDestination;
import org.springframework.cloud.stream.binder.test.TestChannelBinderConfiguration;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.messaging.support.GenericMessage;

import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

@ExtendWith(OutputCaptureExtension.class)
class MessagingLoggingInterceptorTest {

    private static ConfigurableApplicationContext start() {
        return new SpringApplicationBuilder(TestChannelBinderConfiguration.getCompleteConfiguration(TestConfig.class))
                .web(WebApplicationType.NONE)
                .run("--spring.config.name=messaging-logging-test",
                        "--spring.cloud.function.definition=consumeJob",
                        "--spring.cloud.stream.bindings.consumeJob-in-0.destination=jobs",
                        "--spring.cloud.stream.bindings.result-out-0.destination=results",
                        "--spring.cloud.stream.default-binder=integration",
                        "--management.tracing.export.zipkin.enabled=false");
    }

    @Test
    void logsPublishedAndReceivedMessagesWithDestination(CapturedOutput output) {
        try (ConfigurableApplicationContext context = start()) {
            context.getBean(InputDestination.class).send(new GenericMessage<>(bytes("ok")), "jobs");
            context.getBean(StreamBridge.class).send("result-out-0", "done");

            assertThat(output)
                    .contains("Message received destination=jobs binding=consumeJob-in-0")
                    .contains("Message published destination=results binding=result-out-0");
        }
    }

    @Test
    void logsFailedHandlingWithStackTrace(CapturedOutput output) {
        try (ConfigurableApplicationContext context = start()) {
            catchThrowable(() -> context.getBean(InputDestination.class).send(new GenericMessage<>(bytes("fail")), "jobs"));

            assertThat(output)
                    .contains("Message handling failed destination=jobs binding=consumeJob-in-0")
                    .contains("IllegalStateException: boom");
        }
    }

    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    @Configuration
    @EnableAutoConfiguration
    @Import(MessagingLoggingInterceptor.class)
    static class TestConfig {

        @Bean
        public Consumer<String> consumeJob() {
            return payload -> {
                if ("fail".equals(payload)) {
                    throw new IllegalStateException("boom");
                }
            };
        }
    }
}
