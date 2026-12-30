package com.yitinsun.registration.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.yitinsun.registration.api.LoginRequest;
import com.yitinsun.registration.api.RegisterRequest;
import com.yitinsun.registration.domain.AuthEventType;
import com.yitinsun.registration.domain.RefreshToken;
import com.yitinsun.registration.domain.UserAccount;
import com.yitinsun.registration.persistence.AuthAuditLogRepository;
import com.yitinsun.registration.persistence.RefreshTokenRepository;
import com.yitinsun.registration.persistence.UserRepository;
import com.yitinsun.registration.security.RefreshTokenHasher;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class AuthServiceTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository users;

    @Autowired
    private RefreshTokenRepository refreshTokens;

    @Autowired
    private AuthAuditLogRepository auditLogs;

    @Autowired
    private RefreshTokenHasher hasher;

    @Test
    void registerCreatesUserHashedPasswordFamilyAndAudit() {
        String email = uniqueEmail();
        AuthResult result = authService.register(register(email, uniqueUsername()), "127.0.0.1", "test");
        UserAccount user = users.findByEmail(email).orElseThrow();
        assertNotEquals("twelve-chars!", user.getPasswordHash());
        assertFalse(user.getPasswordHash().contains("twelve-chars!"));
        List<RefreshToken> family = refreshTokens.findByUserId(user.getId());
        assertEquals(1, family.size());
        assertEquals(hasher.hash(result.rawRefreshToken()), family.getFirst().getTokenHash());
        assertTrue(auditLogs.findByEventType(AuthEventType.REGISTER).stream()
                .anyMatch(row -> user.getId().equals(row.getUserId())));
    }

    @Test
    void registerDuplicateEmailConflicts() {
        String email = uniqueEmail();
        authService.register(register(email, uniqueUsername()), "127.0.0.1", "test");
        assertThrows(
                DuplicateAccountException.class,
                () -> authService.register(register(email, uniqueUsername()), "127.0.0.1", "test"));
        assertEquals(1, users.findAll().stream().filter(user -> email.equals(user.getEmail())).count());
    }

    @Test
    void loginSuccessResetsFailuresAndAudits() {
        String email = uniqueEmail();
        authService.register(register(email, uniqueUsername()), "127.0.0.1", "test");
        authService.login(new LoginRequest(email, "twelve-chars!"), "127.0.0.1", "test");
        UserAccount user = users.findByEmail(email).orElseThrow();
        assertEquals(0, user.getFailedAttempts());
        assertTrue(auditLogs.findByEventType(AuthEventType.LOGIN_SUCCESS).stream()
                .anyMatch(row -> user.getId().equals(row.getUserId())));
    }

    @Test
    void loginUnknownEmailFailsLikeBadPasswordAndDummyHashExists() {
        assertNotNull(authService.dummyPasswordHash());
        assertThrows(
                AuthFailedException.class,
                () -> authService.login(new LoginRequest(uniqueEmail(), "twelve-chars!"), "127.0.0.1", "test"));
    }

    @Test
    void fiveFailedLoginsLockAccount() {
        String email = uniqueEmail();
        authService.register(register(email, uniqueUsername()), "127.0.0.1", "test");
        for (int i = 0; i < 5; i++) {
            assertThrows(
                    AuthFailedException.class,
                    () -> authService.login(new LoginRequest(email, "wrong-password"), "127.0.0.1", "test"));
        }
        UserAccount user = users.findByEmail(email).orElseThrow();
        assertNotNull(user.getLockedUntil());
        Instant expected = Instant.now().plus(Duration.ofMinutes(15));
        assertTrue(Duration.between(user.getLockedUntil(), expected).abs().toMinutes() < 2);
        assertTrue(auditLogs.findByEventType(AuthEventType.ACCOUNT_LOCKED).stream()
                .anyMatch(row -> user.getId().equals(row.getUserId())));
    }

    @Test
    void loginWhileLockedFailsWithoutUnlocking() {
        String email = uniqueEmail();
        authService.register(register(email, uniqueUsername()), "127.0.0.1", "test");
        for (int i = 0; i < 5; i++) {
            assertThrows(
                    AuthFailedException.class,
                    () -> authService.login(new LoginRequest(email, "wrong-password"), "127.0.0.1", "test"));
        }
        Instant lockedUntil = users.findByEmail(email).orElseThrow().getLockedUntil();
        assertThrows(
                AuthFailedException.class,
                () -> authService.login(new LoginRequest(email, "twelve-chars!"), "127.0.0.1", "test"));
        UserAccount user = users.findByEmail(email).orElseThrow();
        assertEquals(lockedUntil, user.getLockedUntil());
        assertEquals(5, user.getFailedAttempts());
    }

    @Test
    void refreshRotatesTokenInSameFamily() {
        AuthResult registered = authService.register(register(uniqueEmail(), uniqueUsername()), "127.0.0.1", "test");
        RefreshToken original = refreshTokens.findByTokenHash(hasher.hash(registered.rawRefreshToken())).orElseThrow();
        AuthResult rotated = authService.rotateRefreshToken(registered.rawRefreshToken(), "127.0.0.1", "test");
        RefreshToken revoked = refreshTokens.findById(original.getId()).orElseThrow();
        RefreshToken successor = refreshTokens.findByTokenHash(hasher.hash(rotated.rawRefreshToken())).orElseThrow();
        assertTrue(revoked.isRevoked());
        assertEquals(original.getFamilyId(), successor.getFamilyId());
        assertTrue(auditLogs.findByEventType(AuthEventType.TOKEN_REFRESH).stream()
                .anyMatch(row -> original.getUserId().equals(row.getUserId())));
    }

    @Test
    void refreshRevokedTokenRevokesFamily() {
        AuthResult registered = authService.register(register(uniqueEmail(), uniqueUsername()), "127.0.0.1", "test");
        AuthResult rotated = authService.rotateRefreshToken(registered.rawRefreshToken(), "127.0.0.1", "test");
        assertThrows(
                AuthFailedException.class,
                () -> authService.rotateRefreshToken(registered.rawRefreshToken(), "127.0.0.1", "test"));
        RefreshToken successor = refreshTokens.findByTokenHash(hasher.hash(rotated.rawRefreshToken())).orElseThrow();
        assertTrue(successor.isRevoked());
        assertTrue(auditLogs.findByEventType(AuthEventType.TOKEN_REUSE_DETECTED).stream()
                .anyMatch(row -> successor.getUserId().equals(row.getUserId())));
    }

    @Test
    void refreshPastFamilyExpiryIsRejected() {
        AuthResult registered = authService.register(register(uniqueEmail(), uniqueUsername()), "127.0.0.1", "test");
        RefreshToken token = refreshTokens.findByTokenHash(hasher.hash(registered.rawRefreshToken())).orElseThrow();
        token.setFamilyExpiresAt(Instant.now().minusSeconds(5));
        token.setExpiresAt(Instant.now().minusSeconds(5));
        refreshTokens.save(token);
        assertThrows(
                AuthFailedException.class,
                () -> authService.rotateRefreshToken(registered.rawRefreshToken(), "127.0.0.1", "test"));
        RefreshToken unchanged = refreshTokens.findById(token.getId()).orElseThrow();
        assertTrue(unchanged.getFamilyExpiresAt().isBefore(Instant.now()));
    }

    @Test
    void logoutRevokesPresentedToken() {
        AuthResult registered = authService.register(register(uniqueEmail(), uniqueUsername()), "127.0.0.1", "test");
        authService.logout(registered.rawRefreshToken(), "127.0.0.1", "test");
        RefreshToken token = refreshTokens.findByTokenHash(hasher.hash(registered.rawRefreshToken())).orElseThrow();
        assertTrue(token.isRevoked());
        assertTrue(auditLogs.findByEventType(AuthEventType.LOGOUT).stream()
                .anyMatch(row -> token.getUserId().equals(row.getUserId())));
    }

    private static RegisterRequest register(String email, String username) {
        return new RegisterRequest("Ada Lovelace", username, email, "twelve-chars!");
    }

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    private static String uniqueUsername() {
        return "user" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
