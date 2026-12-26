package org.iqmalr.hms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.constant.PurchaseOrderStatus;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_purchase_order")
public class PurchaseOrder extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID supplierId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PurchaseOrderStatus status;
    @Column(nullable = false, updatable = false)
    private UUID orderedBy;
}
