package com.matreshla.vk_oauth.delivery.http;

public class OAuthStateMismatchException extends RuntimeException {
    public OAuthStateMismatchException() {
        super("OAuth state does not match the state cookie");
    }
}
