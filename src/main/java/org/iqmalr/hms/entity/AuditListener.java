package org.iqmalr.hms.entity;

import org.iqmalr.hms.service.AuditService;
import jakarta.persistence.PostPersist;
import jakarta.persistence.PostRemove;
import jakarta.persistence.PostUpdate;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

@Component
public class AuditListener {
    private final AuditService auditService;

    public AuditListener(@Lazy AuditService auditService) {
        this.auditService = auditService;
    }

    @PostPersist
    void created(HasId entity) {
        record(AuditService.CREATE, entity);
    }

    @PostUpdate
    void updated(HasId entity) {
        record(AuditService.UPDATE, entity);
    }

    @PostRemove
    void removed(HasId entity) {
        record(AuditService.DELETE, entity);
    }

    private void record(String action, HasId entity) {
        auditService.record(action, entity.getClass().getSimpleName(), entity.getId());
    }
}
