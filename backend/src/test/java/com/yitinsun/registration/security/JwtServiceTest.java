package com.yitinsun.registration.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.yitinsun.registration.config.AuthProperties;
import com.yitinsun.registration.domain.UserAccount;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;

class JwtServiceTest {

    private static final String KEY = "unit-test-signing-key-32-bytes!!";

    @Test
    void issueThenParseMatchesClaimsAndTenMinuteExpiry() {
        Instant before = Instant.now();
        JwtService service = service(Clock.systemUTC(), "control-center");
        UserAccount user = user(before);
        String token = service.issue(user);
        Jwt jwt = service.parse(token);
        Instant after = Instant.now();
        assertEquals(user.getId().toString(), jwt.getSubject());
        assertEquals(user.getEmail(), jwt.getClaimAsString("email"));
        assertEquals(user.getRole(), jwt.getClaimAsString("role"));
        Instant expiresAt = jwt.getExpiresAt();
        assertTrue(!expiresAt.isBefore(before.plus(10, ChronoUnit.MINUTES).minusSeconds(2)));
        assertTrue(!expiresAt.isAfter(after.plus(10, ChronoUnit.MINUTES).plusSeconds(2)));
        assertTrue(Duration.between(jwt.getIssuedAt(), expiresAt).toMinutes() == 10
                || Duration.between(jwt.getIssuedAt(), expiresAt).toSeconds() == 600);
    }

    @Test
    void tamperedSignatureIsRejected() {
        JwtService service = service(Clock.systemUTC(), "control-center");
        String token = service.issue(user(Instant.now()));
        String tampered = token.substring(0, token.length() - 2) + "aa";
        assertThrows(JwtException.class, () -> service.parse(tampered));
    }

    @Test
    void expiredTokenIsRejected() {
        Instant past = Instant.now().minus(20, ChronoUnit.MINUTES);
        JwtService issuer = service(Clock.fixed(past, ZoneOffset.UTC), "control-center");
        String token = issuer.issue(user(past));
        JwtService current = service(Clock.systemUTC(), "control-center");
        assertThrows(JwtException.class, () -> current.parse(token));
    }

    @Test
    void wrongAudienceIsRejected() {
        JwtService issuer = service(Clock.systemUTC(), "control-center");
        String token = issuer.issue(user(Instant.now()));
        JwtService other = service(Clock.systemUTC(), "other-audience");
        assertThrows(RuntimeException.class, () -> other.parse(token));
    }

    private static JwtService service(Clock clock, String audience) {
        return new JwtService(
                new AuthProperties(KEY, "control-center-registration", audience, false),
                clock);
    }

    private static UserAccount user(Instant now) {
        return new UserAccount(
                UUID.fromString("6f1c0b3e-1d2a-4c55-9a10-0e5b2a7c4d11"),
                "ada@example.com",
                "ada.lovelace",
                "hash",
                "Ada Lovelace",
                now);
    }
}
