package org.iqmalr.hms.pharmacy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.iqmalr.hms.common.BaseEntity;
import org.iqmalr.hms.constant.DbBash;

@Getter
@Setter
@Entity
@Table(name = "m_medicine")
@SQLDelete(sql = "UPDATE m_medicine" + DbBash.SOFT_DELETE_SQL)
@SQLRestriction(DbBash.SOFT_DELETE_FILTER)
public class Medicine extends BaseEntity {
    @Column(nullable = false)
    private String name;
    @Column(nullable = false)
    private String unit;
    private String kfaCode;
}
