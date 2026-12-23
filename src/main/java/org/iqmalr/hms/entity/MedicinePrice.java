package org.iqmalr.hms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "m_medicine_price")
public class MedicinePrice extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID medicineId;
    @Column(nullable = false)
    private long price;
}
