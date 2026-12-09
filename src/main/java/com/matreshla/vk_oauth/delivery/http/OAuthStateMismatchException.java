package com.matreshla.vk_oauth.delivery.http;

/** The OAuth callback state does not match the state bound to this browser (login CSRF protection). */
public class OAuthStateMismatchException extends RuntimeException {
    public OAuthStateMismatchException() {
        super("OAuth state does not match the state cookie");
    }
}
