package org.iqmalr.hms.entity;

import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.constant.EncounterType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_encounter")
public class Encounter extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID patientId;
    @Column(updatable = false)
    private UUID scheduleId;
    @Column(nullable = false, updatable = false)
    private UUID departmentId;
    @Column(nullable = false, updatable = false)
    private UUID practitionerId;
    @Column(nullable = false, updatable = false)
    private LocalDate visitDate;
    @Column(updatable = false)
    private Integer queueNumber;
    @Column(updatable = false)
    private UUID sourceEncounterId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private EncounterType type = EncounterType.AMB;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EncounterStatus status;
    @Version
    private long version;
    @Column(insertable = false, updatable = false)
    private String satusehatId;
    private String sepNumber;
}
