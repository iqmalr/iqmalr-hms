package org.iqmalr.hms.entity;

import org.iqmalr.hms.constant.OutboxStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_outbox_event")
public class OutboxEvent extends FacilityEntity {
    public static final String ENCOUNTER_COMPLETED = "ENCOUNTER_COMPLETED";

    @Column(nullable = false, updatable = false)
    private String type;
    @Column(nullable = false, updatable = false)
    private UUID aggregateId;
    @Column(updatable = false)
    private String payload;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OutboxStatus status;
    @Column(nullable = false)
    private int attempts;
    @Column(nullable = false)
    private Instant nextAttemptAt;
    private String lastError;
}
