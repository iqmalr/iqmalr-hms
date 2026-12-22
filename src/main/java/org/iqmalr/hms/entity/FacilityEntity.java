package org.iqmalr.hms.entity;

import org.iqmalr.hms.security.Current;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;

import java.util.UUID;

@Getter
@Setter
@MappedSuperclass
@Filter(name = FacilityEntity.FILTER, condition = FacilityEntity.CONDITION)
public abstract class FacilityEntity extends BaseEntity {
    public static final String FILTER = "facilityFilter";
    public static final String PARAMETER = "facilityId";
    public static final String CONDITION = "facility_id = :" + PARAMETER;

    @Column(nullable = false, updatable = false)
    private UUID facilityId;

    @PrePersist
    void assignFacility() {
        if (facilityId == null) {
            facilityId = Current.requireFacility();
        }
    }
}
