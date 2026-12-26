package org.iqmalr.hms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.constant.ReferralDirection;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_referral")
public class Referral extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID encounterId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private ReferralDirection direction;
    @Column(nullable = false, updatable = false)
    private String facilityName;
    @Column(updatable = false)
    private String referralNumber;
    @Column(nullable = false, updatable = false)
    private String diagnosisCode;
    @Column(nullable = false, updatable = false)
    private String reason;
    @Column(nullable = false, updatable = false)
    private UUID recordedBy;
}
