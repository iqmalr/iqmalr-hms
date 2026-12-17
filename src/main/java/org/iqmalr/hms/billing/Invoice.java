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
@Table(name = "t_invoice")
public class Invoice extends FacilityEntity {
    public enum Status {
        UNPAID, PARTIALLY_PAID, PAID
    }

    @Column(nullable = false, updatable = false)
    private UUID encounterId;
    @Column(nullable = false, updatable = false)
    private UUID patientId;
    @Column(nullable = false, updatable = false)
    private String invoiceNumber;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;
    @Column(nullable = false, updatable = false)
    private long totalAmount;
    @Column(nullable = false)
    private long paidAmount;

    public long getOutstandingAmount() {
        return totalAmount - paidAmount;
    }
}
