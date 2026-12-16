package org.iqmalr.hms.emr;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.common.FacilityEntity;

import java.math.BigDecimal;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_vital_sign")
public class VitalSign extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID encounterId;
    private Integer systolic;
    private Integer diastolic;
    private Integer heartRate;
    private Integer respiratoryRate;
    private BigDecimal temperature;
    private BigDecimal weight;
    private BigDecimal height;
    private UUID recordedBy;
}
