package org.iqmalr.hms.billing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.common.FacilityEntity;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_invoice_item")
public class InvoiceItem extends FacilityEntity {
    public enum Type {
        REGISTRATION, SERVICE, MEDICINE
    }

    @Column(nullable = false, updatable = false)
    private UUID invoiceId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Type type;
    @Column(updatable = false)
    private UUID sourceId;
    @Column(nullable = false, updatable = false)
    private String description;
    @Column(nullable = false, updatable = false)
    private int quantity;
    @Column(nullable = false, updatable = false)
    private long unitPrice;
    @Column(nullable = false, updatable = false)
    private long amount;

    public static InvoiceItem of(Type type, UUID sourceId, String description, int quantity, long unitPrice) {
        InvoiceItem item = new InvoiceItem();
        item.setType(type);
        item.setSourceId(sourceId);
        item.setDescription(description);
        item.setQuantity(quantity);
        item.setUnitPrice(unitPrice);
        item.setAmount(Math.multiplyExact(unitPrice, quantity));
        return item;
    }
}
