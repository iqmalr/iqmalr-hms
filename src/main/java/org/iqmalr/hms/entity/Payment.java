package org.iqmalr.hms.entity;

import org.iqmalr.hms.constant.PaymentMethod;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_payment")
public class Payment extends FacilityEntity {

    private UUID invoiceId;
    @Column(updatable = false)
    private UUID encounterId;
    @Column(nullable = false, updatable = false)
    private long amount;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private PaymentMethod method;
    @Column(updatable = false)
    private String reference;
    @Column(updatable = false)
    private UUID createdBy;
    private Instant voidedAt;
    private UUID voidedBy;
    private String voidReason;
}
