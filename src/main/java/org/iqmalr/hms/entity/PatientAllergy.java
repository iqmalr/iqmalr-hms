package org.iqmalr.hms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.constant.AllergyCategory;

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
    private String snomedCode;
    @Enumerated(EnumType.STRING)
    private AllergyCategory category;
}
