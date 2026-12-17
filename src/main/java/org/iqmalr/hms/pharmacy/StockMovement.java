package org.iqmalr.hms.pharmacy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.common.Current;
import org.iqmalr.hms.common.FacilityEntity;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_stock_movement")
public class StockMovement extends FacilityEntity {
    public enum Type {
        RECEIVE, DISPENSE, ADJUST
    }

    @Column(nullable = false, updatable = false)
    private UUID batchId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Type type;
    @Column(nullable = false, updatable = false)
    private int quantity;
    @Column(updatable = false)
    private String reference;
    @Column(updatable = false)
    private String reason;
    @Column(updatable = false)
    private UUID userId;

    public static StockMovement of(UUID batchId, Type type, int quantity, String reference, String reason) {
        StockMovement movement = new StockMovement();
        movement.setBatchId(batchId);
        movement.setType(type);
        movement.setQuantity(quantity);
        movement.setReference(reference);
        movement.setReason(reason);
        movement.setUserId(Current.userId());
        return movement;
    }
}
