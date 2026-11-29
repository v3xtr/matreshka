package com.matreshka.authservice.application.port;

public interface NotificationUseCase {
    void sendMail(String to);
    void sendSms(String to);
}
