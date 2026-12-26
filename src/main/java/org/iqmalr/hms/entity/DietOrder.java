package org.iqmalr.hms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.constant.DietForm;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_diet_order")
public class DietOrder extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID encounterId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private DietForm form;
    @Column(updatable = false)
    private String instructions;
    @Column(nullable = false, updatable = false)
    private UUID orderedBy;
    private Instant stoppedAt;
}
