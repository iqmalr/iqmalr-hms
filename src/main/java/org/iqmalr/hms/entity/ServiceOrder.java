package org.iqmalr.hms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.constant.OrderStatus;
import org.iqmalr.hms.constant.ServiceCategory;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_service_order")
public class ServiceOrder extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID encounterId;
    @Column(nullable = false, updatable = false)
    private UUID serviceId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private ServiceCategory category;
    @Column(updatable = false)
    private String accessionNumber;
    private String specimen;
    private String specimenCode;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;
    @Column(nullable = false, updatable = false)
    private UUID orderedBy;
    private UUID performedBy;
    private Instant performedAt;
    private String result;
    private String impression;
    private UUID resultedBy;
    private Instant resultedAt;
    private UUID validatedBy;
    private Instant validatedAt;
    private String cancelReason;
}
