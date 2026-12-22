package org.iqmalr.hms.service;

import java.util.UUID;

public interface AuditService {
    String CREATE = "CREATE";
    String UPDATE = "UPDATE";
    String DELETE = "DELETE";
    String READ = "READ";

    void record(String action, String entityType, Object entityId);

    void record(String action, String entityType, Object entityId, UUID patientId);
}
