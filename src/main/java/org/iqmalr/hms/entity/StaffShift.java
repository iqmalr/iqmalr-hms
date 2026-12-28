package org.iqmalr.hms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.constant.ShiftType;

import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_staff_shift")
public class StaffShift extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID userId;
    @Column(nullable = false, updatable = false)
    private LocalDate shiftDate;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private ShiftType shift;
}
