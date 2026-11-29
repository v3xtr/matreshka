package com.matreshka.authservice.internal.infrastructure.notification;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.internal.exceptions.ExternalServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SmsVerificationChannelTest {

    private MockRestServiceServer server;
    private SmsVerificationChannel channel;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        channel = new SmsVerificationChannel(builder, new SmsRuProperties("api-key"));
    }

    @Test
    void postsCodeWithApiKeyInBodyNotUrl() {
        server.expect(requestTo(SmsVerificationChannel.SMS_SEND_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().formDataContains(Map.of("api_id", "api-key", "to", "79991234567", "msg", "123456", "json", "1")))
                .andRespond(withSuccess("""
                        {"status":"OK","sms":{"79991234567":{"status":"OK","sms_id":"1"}}}
                        """, MediaType.APPLICATION_JSON));

        assertThatCode(() -> channel.deliver("+79991234567", "123456")).doesNotThrowAnyException();
        assertThat(channel.type()).isEqualTo(VerificationType.SMS);
        server.verify();
    }

    @Test
    void perNumberErrorIsReportedEvenWhenRequestSucceeded() {
        server.expect(requestTo(SmsVerificationChannel.SMS_SEND_URL))
                .andRespond(withSuccess("""
                        {"status":"OK","sms":{"79991234567":{"status":"ERROR","status_code":207}}}
                        """, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> channel.deliver("+79991234567", "123456")).isInstanceOf(ExternalServiceException.class).hasMessage("Failed to send verification SMS");
    }

    @Test
    void providerErrorStatusIsReported() {
        server.expect(requestTo(SmsVerificationChannel.SMS_SEND_URL))
                .andRespond(withSuccess("{\"status\":\"ERROR\",\"status_code\":200}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> channel.deliver("+79991234567", "123456")).isInstanceOf(ExternalServiceException.class).hasMessage("Failed to send verification SMS");
    }

    @Test
    void httpFailureIsReportedAsExternalServiceError() {
        server.expect(requestTo(SmsVerificationChannel.SMS_SEND_URL)).andRespond(withServerError());

        assertThatThrownBy(() -> channel.deliver("+79991234567", "123456"))
                .isInstanceOf(ExternalServiceException.class)
                .hasMessage("Failed to send verification SMS")
                .hasCauseInstanceOf(RestClientException.class);
    }
}
