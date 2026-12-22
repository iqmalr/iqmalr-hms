package org.iqmalr.hms.entity;

import org.iqmalr.hms.constant.InvoiceStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_invoice")
public class Invoice extends FacilityEntity {

    @Column(nullable = false, updatable = false)
    private UUID encounterId;
    @Column(nullable = false, updatable = false)
    private UUID patientId;
    @Column(nullable = false, updatable = false)
    private String invoiceNumber;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InvoiceStatus status;
    @Column(nullable = false, updatable = false)
    private long totalAmount;
    @Column(nullable = false)
    private long paidAmount;

    public long getOutstandingAmount() {
        return totalAmount - paidAmount;
    }
}
