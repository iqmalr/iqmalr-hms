package org.iqmalr.hms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_bed_assignment")
public class BedAssignment extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID encounterId;
    @Column(nullable = false, updatable = false)
    private UUID patientId;
    @Column(nullable = false, updatable = false)
    private UUID bedId;
    @Column(nullable = false, updatable = false)
    private long dailyRate;
    @Column(nullable = false, updatable = false)
    private Instant assignedAt;
    private Instant releasedAt;
}
