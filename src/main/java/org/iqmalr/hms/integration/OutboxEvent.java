package org.iqmalr.hms.integration;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.common.FacilityEntity;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_outbox_event")
public class OutboxEvent extends FacilityEntity {
    public static final String ENCOUNTER_COMPLETED = "ENCOUNTER_COMPLETED";

    public enum Status {
        PENDING, SENT, FAILED, DEAD
    }

    @Column(nullable = false, updatable = false)
    private String type;
    @Column(nullable = false, updatable = false)
    private UUID aggregateId;
    @Column(updatable = false)
    private String payload;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;
    @Column(nullable = false)
    private int attempts;
    @Column(nullable = false)
    private Instant nextAttemptAt;
    private String lastError;
}
