package com.matreshka.authservice.internal.infrastructure.notification;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.application.port.VerificationChannel;
import com.matreshka.authservice.internal.exceptions.ExternalServiceException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.MissingNode;

@Component
@Slf4j
public class SmsVerificationChannel implements VerificationChannel {

    static final String SMS_SEND_URL = "https://sms.ru/sms/send";
    private static final String STATUS_OK = "OK";

    private final RestClient restClient;
    private final SmsRuProperties properties;

    public SmsVerificationChannel(RestClient.Builder restClientBuilder, SmsRuProperties properties) {
        this.restClient = restClientBuilder.build();
        this.properties = properties;
    }

    @Override
    public VerificationType type() {
        return VerificationType.SMS;
    }

    @Override
    public void deliver(String target, String code) {
        String phone = VerificationType.SMS.normalize(target).substring(1);

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("api_id", properties.apiId());
        form.add("to", phone);
        form.add("msg", code);
        form.add("json", "1");

        JsonNode response;

        try {
            response = restClient.post()
                    .uri(SMS_SEND_URL)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientException e) {
            throw new ExternalServiceException("Failed to send verification SMS", e);
        }

        if (response == null) {
            log.error("sms.ru returned empty response");
            throw new ExternalServiceException("Failed to send verification SMS");
        }

        if (!STATUS_OK.equals(response.path("status").asString())) {
            log.error("sms.ru rejected request: status_code={}, status_text={}",
                    response.path("status_code").asString(), response.path("status_text").asString());
            throw new ExternalServiceException("Failed to send verification SMS");
        }

        JsonNode result = numberResult(response.path("sms"), phone);

        if (!STATUS_OK.equals(result.path("status").asString())) {
            log.error("sms.ru rejected verification SMS: status_code={}, status_text={}",
                    result.path("status_code").asString(), result.path("status_text").asString());
            throw new ExternalServiceException("Failed to send verification SMS");
        }
    }

    private static JsonNode numberResult(JsonNode sms, String phone) {
        if (sms.has(phone)) {
            return sms.get(phone);
        }

        return sms.size() == 1 ? sms.values().iterator().next() : MissingNode.getInstance();
    }
}
