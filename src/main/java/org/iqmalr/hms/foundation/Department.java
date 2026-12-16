package org.iqmalr.hms.foundation;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.iqmalr.hms.common.FacilityEntity;
import org.iqmalr.hms.common.FacilityIdResolver;
import org.iqmalr.hms.constant.DbBash;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "m_department")
@SQLDelete(sql = "UPDATE m_department" + DbBash.SOFT_DELETE_SQL)
@SQLRestriction(DbBash.SOFT_DELETE_FILTER)
@FilterDef(name = FacilityEntity.FILTER, autoEnabled = true, applyToLoadByKey = true,
        parameters = @ParamDef(name = FacilityEntity.PARAMETER, type = UUID.class, resolver = FacilityIdResolver.class))
public class Department extends FacilityEntity {
    @Column(nullable = false)
    private String name;
    private String satusehatLocationId;
}
