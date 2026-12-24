package org.iqmalr.hms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.iqmalr.hms.constant.DbBash;

@Getter
@Setter
@Entity
@Table(name = "m_ward")
@SQLDelete(sql = "UPDATE m_ward" + DbBash.SOFT_DELETE_SQL)
@SQLRestriction(DbBash.SOFT_DELETE_FILTER)
public class Ward extends FacilityEntity {
    @Column(nullable = false)
    private String name;
}
