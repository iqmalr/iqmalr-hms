package org.iqmalr.hms.pharmacy;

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
@Table(name = "t_dispense_item")
public class DispenseItem extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID prescriptionItemId;
    @Column(nullable = false, updatable = false)
    private UUID batchId;
    @Column(nullable = false, updatable = false)
    private int quantity;
}
