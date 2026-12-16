package org.iqmalr.hms.patient;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.common.BaseEntity;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "m_patient_allergy")
public class PatientAllergy extends BaseEntity {
    @Column(nullable = false, updatable = false)
    private UUID patientId;
    private UUID medicineId;
    private String substanceText;
    private String note;
}
