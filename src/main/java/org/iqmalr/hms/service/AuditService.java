package org.iqmalr.hms.service;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.security.CurrentUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuditService {
    public static final String CREATE = "CREATE";
    public static final String UPDATE = "UPDATE";
    public static final String DELETE = "DELETE";
    public static final String READ = "READ";

    private final JdbcTemplate jdbc;

    public void record(String action, String entityType, Object entityId) {
        record(action, entityType, entityId, null);
    }

    public void record(String action, String entityType, Object entityId, UUID patientId) {
        CurrentUser user = Current.user();
        jdbc.update("""
                        INSERT INTO t_audit_log (id, facility_id, user_id, username, action, entity_type, entity_id, patient_id, ip)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                UUID.randomUUID(), Current.facilityId(), user == null ? null : user.id(),
                user == null ? null : user.username(), action, entityType,
                entityId == null ? null : entityId.toString(), patientId, remoteAddress());
    }

    private static String remoteAddress() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            return request.getRemoteAddr();
        }
        return null;
    }
}
