package com.yitinsun.registration.config;

import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({AuthProperties.class, CorsProperties.class})
public class SecretConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
