package com.yitinsun.registration.application;

import com.yitinsun.registration.api.AuthResponse;

public record AuthResult(
        AuthResponse authResponse,
        String rawRefreshToken
) {
}
