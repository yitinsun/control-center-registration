package com.yitinsun.registration.application;

import com.yitinsun.registration.api.AuthResponse;
import com.yitinsun.registration.api.LoginRequest;
import com.yitinsun.registration.api.RegisterRequest;
import com.yitinsun.registration.api.UserSummary;
import com.yitinsun.registration.config.ObservabilityConfig;
import com.yitinsun.registration.domain.AuthAuditLog;
import com.yitinsun.registration.domain.AuthEventType;
import com.yitinsun.registration.domain.RefreshToken;
import com.yitinsun.registration.domain.UserAccount;
import com.yitinsun.registration.persistence.AuthAuditLogRepository;
import com.yitinsun.registration.persistence.RefreshTokenRepository;
import com.yitinsun.registration.persistence.UserRepository;
import com.yitinsun.registration.security.JwtService;
import com.yitinsun.registration.security.RefreshTokenHasher;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Duration REFRESH_TTL = Duration.ofDays(7);
    private static final Duration LOCK_TTL = Duration.ofMinutes(15);
    private static final int LOCK_THRESHOLD = 5;

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final AuthAuditLogRepository auditLogs;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenHasher hasher;
    private final JwtService jwtService;
    private final ObservabilityConfig metrics;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();
    private final String dummyPasswordHash;

    public AuthService(
            UserRepository users,
            RefreshTokenRepository refreshTokens,
            AuthAuditLogRepository auditLogs,
            PasswordEncoder passwordEncoder,
            RefreshTokenHasher hasher,
            JwtService jwtService,
            ObservabilityConfig metrics,
            Clock clock) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.auditLogs = auditLogs;
        this.passwordEncoder = passwordEncoder;
        this.hasher = hasher;
        this.jwtService = jwtService;
        this.metrics = metrics;
        this.clock = clock;
        this.dummyPasswordHash = passwordEncoder.encode("dummy-password-value");
    }

    @Transactional
    public AuthResult register(RegisterRequest request, String ipAddress, String userAgent) {
        String email = normalizeEmail(request.email());
        if (users.existsByEmail(email) || users.existsByUsername(request.username())) {
            throw new DuplicateAccountException();
        }
        Instant now = clock.instant();
        UserAccount user = new UserAccount(
                UUID.randomUUID(),
                email,
                request.username(),
                passwordEncoder.encode(request.password()),
                request.fullName(),
                now);
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateAccountException();
        }
        IssuedRefresh issued = issueFamily(user.getId(), now, now.plus(REFRESH_TTL));
        audit(user.getId(), email, AuthEventType.REGISTER, ipAddress, userAgent, now);
        metrics.registerSuccess();
        return result(user, issued.rawToken());
    }

    @Transactional(noRollbackFor = AuthFailedException.class)
    public AuthResult login(LoginRequest request, String ipAddress, String userAgent) {
        String email = normalizeEmail(request.email());
        Instant now = clock.instant();
        UserAccount user = users.findByEmail(email).orElse(null);
        if (user == null) {
            passwordEncoder.matches(request.password(), dummyPasswordHash);
            audit(null, email, AuthEventType.LOGIN_FAILURE, ipAddress, userAgent, now);
            metrics.loginFailure();
            throw new AuthFailedException();
        }
        if (!user.isEnabled() || isLocked(user, now)) {
            passwordEncoder.matches(request.password(), user.getPasswordHash());
            audit(user.getId(), email, AuthEventType.LOGIN_FAILURE, ipAddress, userAgent, now);
            metrics.loginFailure();
            throw new AuthFailedException();
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            int failures = user.getFailedAttempts() + 1;
            user.setFailedAttempts(failures);
            user.setUpdatedAt(now);
            if (failures >= LOCK_THRESHOLD) {
                user.setLockedUntil(now.plus(LOCK_TTL));
                audit(user.getId(), email, AuthEventType.ACCOUNT_LOCKED, ipAddress, userAgent, now);
            }
            users.save(user);
            audit(user.getId(), email, AuthEventType.LOGIN_FAILURE, ipAddress, userAgent, now);
            metrics.loginFailure();
            throw new AuthFailedException();
        }
        user.setFailedAttempts(0);
        user.setLockedUntil(null);
        user.setUpdatedAt(now);
        users.save(user);
        IssuedRefresh issued = issueFamily(user.getId(), now, now.plus(REFRESH_TTL));
        audit(user.getId(), email, AuthEventType.LOGIN_SUCCESS, ipAddress, userAgent, now);
        metrics.loginSuccess();
        return result(user, issued.rawToken());
    }

    @Transactional(noRollbackFor = AuthFailedException.class)
    public AuthResult rotateRefreshToken(String rawToken, String ipAddress, String userAgent) {
        Instant now = clock.instant();
        if (rawToken == null || rawToken.isBlank()) {
            throw new AuthFailedException();
        }
        RefreshToken current = refreshTokens.findByTokenHashForUpdate(hasher.hash(rawToken))
                .orElseThrow(AuthFailedException::new);
        if (current.isRevoked()) {
            refreshTokens.findByFamilyId(current.getFamilyId()).forEach(RefreshToken::revoke);
            audit(current.getUserId(), null, AuthEventType.TOKEN_REUSE_DETECTED, ipAddress, userAgent, now);
            metrics.refreshReuse();
            throw new AuthFailedException();
        }
        if (!current.getExpiresAt().isAfter(now) || !current.getFamilyExpiresAt().isAfter(now)) {
            throw new AuthFailedException();
        }
        UserAccount user = users.findById(current.getUserId()).orElseThrow(AuthFailedException::new);
        Instant successorExpiry = now.plus(REFRESH_TTL);
        if (successorExpiry.isAfter(current.getFamilyExpiresAt())) {
            successorExpiry = current.getFamilyExpiresAt();
        }
        IssuedRefresh issued = issueToken(
                user.getId(),
                current.getFamilyId(),
                now,
                successorExpiry,
                current.getFamilyExpiresAt());
        current.revoke(issued.entity().getId());
        refreshTokens.save(current);
        audit(user.getId(), user.getEmail(), AuthEventType.TOKEN_REFRESH, ipAddress, userAgent, now);
        return result(user, issued.rawToken());
    }

    @Transactional
    public void logout(String rawToken, String ipAddress, String userAgent) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        Instant now = clock.instant();
        refreshTokens.findByTokenHash(hasher.hash(rawToken)).ifPresent(token -> {
            token.revoke();
            refreshTokens.save(token);
            audit(token.getUserId(), null, AuthEventType.LOGOUT, ipAddress, userAgent, now);
        });
    }

    @Transactional(readOnly = true)
    public UserSummary currentUser(UUID userId) {
        UserAccount user = users.findById(userId).orElseThrow(AuthFailedException::new);
        return toSummary(user);
    }

    public String dummyPasswordHash() {
        return dummyPasswordHash;
    }

    private boolean isLocked(UserAccount user, Instant now) {
        return user.getLockedUntil() != null && user.getLockedUntil().isAfter(now);
    }

    private IssuedRefresh issueFamily(UUID userId, Instant now, Instant familyExpiresAt) {
        return issueToken(userId, UUID.randomUUID(), now, familyExpiresAt, familyExpiresAt);
    }

    private IssuedRefresh issueToken(
            UUID userId,
            UUID familyId,
            Instant now,
            Instant expiresAt,
            Instant familyExpiresAt) {
        String raw = newRawToken();
        RefreshToken entity = new RefreshToken(
                UUID.randomUUID(),
                userId,
                hasher.hash(raw),
                familyId,
                expiresAt,
                familyExpiresAt,
                now);
        refreshTokens.save(entity);
        return new IssuedRefresh(raw, entity);
    }

    private String newRawToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private AuthResult result(UserAccount user, String rawRefreshToken) {
        AuthResponse response = new AuthResponse(
                jwtService.issue(user),
                JwtService.EXPIRES_IN_SECONDS,
                toSummary(user));
        return new AuthResult(response, rawRefreshToken);
    }

    private UserSummary toSummary(UserAccount user) {
        return new UserSummary(
                user.getId(),
                user.getEmail(),
                user.getUsername(),
                user.getFullName(),
                user.getRole());
    }

    private void audit(
            UUID userId,
            String email,
            AuthEventType eventType,
            String ipAddress,
            String userAgent,
            Instant now) {
        auditLogs.save(new AuthAuditLog(
                UUID.randomUUID(),
                userId,
                email,
                eventType,
                ipAddress,
                userAgent,
                now));
    }

    static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    private record IssuedRefresh(String rawToken, RefreshToken entity) {
    }
}
