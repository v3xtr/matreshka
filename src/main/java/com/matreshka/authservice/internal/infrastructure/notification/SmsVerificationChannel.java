package com.matreshka.authservice.internal.infrastructure.notification;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.application.port.VerificationChannel;
import com.matreshka.authservice.internal.exceptions.ExternalServiceException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

@Component
@Slf4j
public class SmsVerificationChannel implements VerificationChannel {

    private static final String SMS_SEND_URL = "https://sms.ru/sms/send";
    private static final String SMS_SEND_QUERY = "?api_id={apiId}&to={to}&msg={msg}&json=1";
    private static final String STATUS_OK = "OK";

    private final RestClient restClient;
    private final String smsApiId;

    public SmsVerificationChannel(
            RestClient.Builder restClientBuilder,
            @Value("${sms.ru.api-id}") String smsApiId
    ) {
        this.restClient = restClientBuilder.build();
        this.smsApiId = smsApiId;
    }

    @Override
    public VerificationType type() {
        return VerificationType.SMS;
    }

    @Override
    public void deliver(String target, String code) {
        JsonNode response;

        try {
            response = restClient.get()
                    .uri(SMS_SEND_URL + SMS_SEND_QUERY, smsApiId, toProviderFormat(target), code)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientException e) {
            log.error("Запрос в sms.ru завершился ошибкой: ", e);
            throw new ExternalServiceException("Не удалось отправить SMS", e);
        }

        if (response == null || !STATUS_OK.equals(response.path("status").asString())) {
            log.error("sms.ru вернул неуспешный ответ: {}", response);
            throw new ExternalServiceException("Не удалось отправить SMS");
        }
    }

    private static String toProviderFormat(String normalizedPhone) {
        return normalizedPhone.replace("+", "");
    }
}
