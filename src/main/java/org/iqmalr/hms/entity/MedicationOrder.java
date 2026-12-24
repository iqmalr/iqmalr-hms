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
@Table(name = "t_medication_order")
public class MedicationOrder extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID encounterId;
    @Column(nullable = false, updatable = false)
    private UUID medicineId;
    @Column(nullable = false, updatable = false)
    private int quantity;
    @Column(updatable = false)
    private String instructions;
    @Column(updatable = false)
    private String allergyOverrideReason;
    @Column(nullable = false, updatable = false)
    private UUID prescriberId;
    private Instant stoppedAt;
    private UUID stoppedBy;
    private String stopReason;
}
