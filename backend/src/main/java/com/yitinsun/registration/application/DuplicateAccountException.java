package com.yitinsun.registration.application;

public class DuplicateAccountException extends RuntimeException {

    public DuplicateAccountException() {
        super("Email or username is already registered");
    }
}
