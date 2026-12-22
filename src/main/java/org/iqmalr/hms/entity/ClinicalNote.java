package org.iqmalr.hms.entity;

import org.iqmalr.hms.constant.ClinicalNoteStatus;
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
@Table(name = "t_clinical_note")
public class ClinicalNote extends FacilityEntity {

    @Column(nullable = false, updatable = false)
    private UUID encounterId;
    @Column(nullable = false, updatable = false)
    private UUID patientId;
    @Column(nullable = false, updatable = false)
    private UUID authorId;
    private String subjective;
    private String objective;
    private String assessment;
    private String plan;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ClinicalNoteStatus status;
    private Instant signedAt;
    private UUID signedBy;
}
