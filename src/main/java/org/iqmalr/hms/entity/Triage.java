package org.iqmalr.hms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.constant.ArrivalMode;
import org.iqmalr.hms.constant.TriageLevel;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_triage")
public class Triage extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID encounterId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private TriageLevel level;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private ArrivalMode arrivalMode;
    @Column(nullable = false, updatable = false)
    private boolean referred;
    @Column(nullable = false, updatable = false)
    private String chiefComplaint;
    private String airway;
    private String breathing;
    private String circulation;
    private String disability;
    private String exposure;
    @Column(nullable = false, updatable = false)
    private UUID recordedBy;
}
