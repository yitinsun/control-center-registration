package com.yitinsun.registration.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI registrationOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Control Center Registration API")
                        .version("0.1.0")
                        .description("Register, sign in, refresh, sign out, and read the current user."));
    }
}
