package com.yitinsun.registration.api;

import java.util.UUID;

public record UserSummary(
        UUID id,
        String email,
        String username,
        String fullName,
        String role
) {
}
