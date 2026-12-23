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
@Table(name = "t_prescription_item")
public class PrescriptionItem extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID prescriptionId;
    @Column(nullable = false, updatable = false)
    private UUID medicineId;
    @Column(nullable = false, updatable = false)
    private int quantity;
    @Column(updatable = false)
    private String instructions;
    @Column(updatable = false)
    private String compoundGroup;
    @Column(updatable = false)
    private Integer compoundQuantity;
    @Column(updatable = false)
    private String compoundForm;
    @Column(updatable = false)
    private String allergyOverrideReason;
}
