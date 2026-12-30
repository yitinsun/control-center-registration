package com.yitinsun.registration.application;

public class AuthFailedException extends RuntimeException {

    public AuthFailedException() {
        super("Authentication failed");
    }
}
