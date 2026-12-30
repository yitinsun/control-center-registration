package com.yitinsun.registration.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "auth_audit_logs")
public class AuthAuditLog {

    @Id
    private UUID id;

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "email_attempted", length = 255)
    private String emailAttempted;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 50)
    private AuthEventType eventType;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    @Column(name = "user_agent")
    private String userAgent;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AuthAuditLog() {
    }

    public AuthAuditLog(
            UUID id,
            UUID userId,
            String emailAttempted,
            AuthEventType eventType,
            String ipAddress,
            String userAgent,
            Instant createdAt) {
        this.id = id;
        this.userId = userId;
        this.emailAttempted = emailAttempted;
        this.eventType = eventType;
        this.ipAddress = ipAddress;
        this.userAgent = userAgent;
        this.createdAt = createdAt;
    }

    public AuthEventType getEventType() {
        return eventType;
    }

    public UUID getUserId() {
        return userId;
    }
}
