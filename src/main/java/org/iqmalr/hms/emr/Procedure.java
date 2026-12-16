package org.iqmalr.hms.emr;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.common.FacilityEntity;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_procedure")
public class Procedure extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID noteId;
    @Column(nullable = false, updatable = false)
    private UUID serviceId;
    @Column(nullable = false, updatable = false)
    private int quantity;
}
