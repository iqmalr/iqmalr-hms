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
@Table(name = "t_purchase_order_item")
public class PurchaseOrderItem extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID orderId;
    @Column(nullable = false, updatable = false)
    private UUID medicineId;
    @Column(nullable = false, updatable = false)
    private int quantity;
    @Column(nullable = false, updatable = false)
    private long unitPrice;
    @Column(nullable = false)
    private int receivedQuantity;
}
