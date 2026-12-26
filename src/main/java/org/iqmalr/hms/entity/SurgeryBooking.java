package org.iqmalr.hms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_surgery_booking")
public class SurgeryBooking extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID orderId;
    @Column(nullable = false)
    private UUID theatreId;
    @Column(nullable = false)
    private UUID surgeonId;
    @Column(nullable = false)
    private Instant startsAt;
    @Column(nullable = false)
    private Instant endsAt;
}
