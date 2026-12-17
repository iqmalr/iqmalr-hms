package org.iqmalr.hms.pharmacy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.common.FacilityEntity;

import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_stock_batch")
public class StockBatch extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID medicineId;
    @Column(nullable = false, updatable = false)
    private String batchNumber;
    @Column(nullable = false, updatable = false)
    private LocalDate expiryDate;
    @Column(nullable = false)
    private int quantityOnHand;
}
