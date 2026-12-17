package org.iqmalr.hms.billing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.common.FacilityEntity;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_payment")
public class Payment extends FacilityEntity {
    public enum Method {
        CASH, CARD, TRANSFER, QRIS
    }

    @Column(nullable = false, updatable = false)
    private UUID invoiceId;
    @Column(nullable = false, updatable = false)
    private long amount;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Method method;
    @Column(updatable = false)
    private String reference;
    @Column(updatable = false)
    private UUID createdBy;
    private Instant voidedAt;
    private UUID voidedBy;
    private String voidReason;
}
