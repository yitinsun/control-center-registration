package com.yitinsun.registration.api;

import com.yitinsun.registration.application.AuthResult;
import com.yitinsun.registration.application.AuthService;
import com.yitinsun.registration.config.AuthProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final boolean cookieSecure;

    public AuthController(AuthService authService, AuthProperties properties) {
        this.authService = authService;
        this.cookieSecure = properties.cookieSecure();
    }

    @GetMapping("/csrf")
    public ResponseEntity<Void> csrf() {
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpReq,
            HttpServletResponse httpRes) {
        AuthResult result = authService.register(
                request, httpReq.getRemoteAddr(), httpReq.getHeader("User-Agent"));
        addRefreshTokenCookie(httpRes, result.rawRefreshToken(), Duration.ofDays(7));
        return ResponseEntity.status(HttpStatus.CREATED).body(result.authResponse());
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpReq,
            HttpServletResponse httpRes) {
        AuthResult result = authService.login(
                request, httpReq.getRemoteAddr(), httpReq.getHeader("User-Agent"));
        addRefreshTokenCookie(httpRes, result.rawRefreshToken(), Duration.ofDays(7));
        return ResponseEntity.ok(result.authResponse());
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(
            @CookieValue(name = "cc_refresh_token", required = false) String refreshToken,
            HttpServletRequest httpReq,
            HttpServletResponse httpRes) {
        AuthResult result = authService.rotateRefreshToken(
                refreshToken, httpReq.getRemoteAddr(), httpReq.getHeader("User-Agent"));
        addRefreshTokenCookie(httpRes, result.rawRefreshToken(), Duration.ofDays(7));
        return ResponseEntity.ok(result.authResponse());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = "cc_refresh_token", required = false) String refreshToken,
            HttpServletRequest httpReq,
            HttpServletResponse httpRes) {
        authService.logout(refreshToken, httpReq.getRemoteAddr(), httpReq.getHeader("User-Agent"));
        addRefreshTokenCookie(httpRes, "", Duration.ZERO);
        return ResponseEntity.noContent().build();
    }

    private void addRefreshTokenCookie(HttpServletResponse response, String token, Duration maxAge) {
        ResponseCookie cookie = ResponseCookie.from("cc_refresh_token", token)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Strict")
                .path("/api/v1/auth")
                .maxAge(maxAge)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
