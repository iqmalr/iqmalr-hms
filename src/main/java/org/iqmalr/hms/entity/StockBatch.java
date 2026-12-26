package org.iqmalr.hms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_stock_batch")
public class StockBatch extends FacilityEntity {
    @Column(updatable = false)
    private UUID depotId;
    @Column(nullable = false, updatable = false)
    private UUID medicineId;
    @Column(nullable = false, updatable = false)
    private String batchNumber;
    @Column(nullable = false, updatable = false)
    private LocalDate expiryDate;
    @Column(nullable = false)
    private int quantityOnHand;
}
