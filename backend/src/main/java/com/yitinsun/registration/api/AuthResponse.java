package com.yitinsun.registration.api;

public record AuthResponse(
        String accessToken,
        long expiresInSeconds,
        UserSummary user
) {
}
