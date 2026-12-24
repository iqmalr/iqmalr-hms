package org.iqmalr.hms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.iqmalr.hms.constant.DbBash;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "m_bed")
@SQLDelete(sql = "UPDATE m_bed" + DbBash.SOFT_DELETE_SQL)
@SQLRestriction(DbBash.SOFT_DELETE_FILTER)
public class Bed extends FacilityEntity {
    @Column(nullable = false)
    private UUID roomId;
    @Column(nullable = false)
    private String code;
    private String satusehatLocationId;
}
