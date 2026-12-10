package com.matreshka.video_converter_worker.internal.logging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.stream.config.BindingServiceProperties;
import org.springframework.integration.config.GlobalChannelInterceptor;
import org.springframework.integration.support.context.NamedComponent;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.stereotype.Component;

/**
 * Logs every broker message this service publishes or consumes, with its destination and binding, and logs
 * failures with their stack trace. The trace id in the log pattern ties these lines to the HTTP request
 * (or the upstream message) that caused them, so a request can be followed from service to service.
 * Payloads are not logged: they can contain personal data.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@GlobalChannelInterceptor(patterns = {"*-in-*", "*-out-*"})
public class MessagingLoggingInterceptor implements ChannelInterceptor {

    private final BindingServiceProperties bindingServiceProperties;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        String binding = bindingName(channel);
        if (isInbound(binding)) {
            log.info("Message received destination={} binding={}", destination(binding), binding);
        }
        return message;
    }

    @Override
    public void afterSendCompletion(Message<?> message, MessageChannel channel, boolean sent, Exception ex) {
        String binding = bindingName(channel);
        if (isInbound(binding)) {
            if (ex != null) {
                log.error("Message handling failed destination={} binding={}", destination(binding), binding, ex);
            }
            return;
        }

        String destination = destination(binding);
        if (ex != null || !sent) {
            log.error("Message publishing failed destination={} binding={}", destination, binding, ex);
        } else {
            log.info("Message published destination={} binding={}", destination, binding);
        }
    }

    private String destination(String binding) {
        return bindingServiceProperties.getBindingDestination(binding);
    }

    private static String bindingName(MessageChannel channel) {
        return channel instanceof NamedComponent named ? named.getComponentName() : String.valueOf(channel);
    }

    private static boolean isInbound(String binding) {
        return binding != null && binding.contains("-in-");
    }
}
