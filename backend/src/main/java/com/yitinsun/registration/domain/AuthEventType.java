package com.yitinsun.registration.domain;

public enum AuthEventType {
    REGISTER,
    LOGIN_SUCCESS,
    LOGIN_FAILURE,
    TOKEN_REFRESH,
    TOKEN_REUSE_DETECTED,
    LOGOUT,
    ACCOUNT_LOCKED
}
