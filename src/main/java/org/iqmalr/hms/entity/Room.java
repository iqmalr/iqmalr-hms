package org.iqmalr.hms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.iqmalr.hms.constant.DbBash;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import org.iqmalr.hms.constant.CareClass;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "m_room")
@SQLDelete(sql = "UPDATE m_room" + DbBash.SOFT_DELETE_SQL)
@SQLRestriction(DbBash.SOFT_DELETE_FILTER)
public class Room extends FacilityEntity {
    @Column(nullable = false)
    private UUID wardId;
    @Column(nullable = false)
    private String name;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CareClass careClass;
    @Column(nullable = false)
    private long dailyRate;
}
