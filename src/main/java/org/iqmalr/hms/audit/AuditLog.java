package org.iqmalr.hms.audit;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.Immutable;
import org.iqmalr.hms.common.FacilityEntity;

import java.time.Instant;
import java.util.UUID;

@Getter
@Entity
@Immutable
@Table(name = "t_audit_log")
@Filter(name = FacilityEntity.FILTER, condition = FacilityEntity.CONDITION)
public class AuditLog {
    @Id
    private UUID id;
    private UUID facilityId;
    private UUID userId;
    private String username;
    private String action;
    private String entityType;
    private String entityId;
    private UUID patientId;
    private String ip;
    private Instant createdAt;
}
