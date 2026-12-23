package org.iqmalr.hms.entity;

import org.iqmalr.hms.constant.EncounterStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_encounter_status_history")
public class EncounterStatusHistory extends FacilityEntity {
    @Column(nullable = false)
    private UUID encounterId;
    @Enumerated(EnumType.STRING)
    private EncounterStatus fromStatus;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EncounterStatus toStatus;
    private UUID userId;
    private String reason;
}
