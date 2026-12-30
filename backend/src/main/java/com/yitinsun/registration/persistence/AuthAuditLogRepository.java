package com.yitinsun.registration.persistence;

import com.yitinsun.registration.domain.AuthAuditLog;
import com.yitinsun.registration.domain.AuthEventType;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthAuditLogRepository extends JpaRepository<AuthAuditLog, UUID> {

    List<AuthAuditLog> findByEventType(AuthEventType eventType);
}
