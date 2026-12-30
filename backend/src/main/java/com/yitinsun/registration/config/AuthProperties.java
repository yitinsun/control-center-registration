package com.yitinsun.registration.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.auth")
public record AuthProperties(
        String jwtSigningKey,
        String jwtIssuer,
        String jwtAudience,
        boolean cookieSecure
) {
}
