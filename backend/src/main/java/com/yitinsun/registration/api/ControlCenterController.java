package com.yitinsun.registration.api;

import com.yitinsun.registration.application.AuthService;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/control-center")
public class ControlCenterController {

    private final AuthService authService;

    public ControlCenterController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/me")
    public UserSummary me(Authentication authentication) {
        return authService.currentUser(UUID.fromString(authentication.getName()));
    }
}
