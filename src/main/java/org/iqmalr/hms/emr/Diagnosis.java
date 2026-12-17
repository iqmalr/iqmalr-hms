package org.iqmalr.hms.emr;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.common.FacilityEntity;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_diagnosis")
public class Diagnosis extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID noteId;
    @Column(nullable = false, updatable = false)
    private String icd10Code;
    @Column(name = "is_primary", nullable = false, updatable = false)
    private boolean primary;
    @Column(insertable = false, updatable = false)
    private String satusehatId;
}
