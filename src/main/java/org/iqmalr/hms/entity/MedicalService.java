package org.iqmalr.hms.entity;

import org.iqmalr.hms.constant.ServiceCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.iqmalr.hms.constant.DbBash;

@Getter
@Setter
@Entity
@Table(name = "m_service")
@SQLDelete(sql = "UPDATE m_service" + DbBash.SOFT_DELETE_SQL)
@SQLRestriction(DbBash.SOFT_DELETE_FILTER)
public class MedicalService extends FacilityEntity {

    @Column(nullable = false)
    private String name;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ServiceCategory category;
    @Column(nullable = false)
    private long price;
    private String icd9Code;
    private String loincCode;
}
