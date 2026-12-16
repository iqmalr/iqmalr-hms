package org.iqmalr.hms.foundation;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.iqmalr.hms.common.BaseEntity;
import org.iqmalr.hms.constant.DbBash;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "m_practitioner")
@SQLDelete(sql = "UPDATE m_practitioner" + DbBash.SOFT_DELETE_SQL)
@SQLRestriction(DbBash.SOFT_DELETE_FILTER)
public class Practitioner extends BaseEntity {
    public enum Type {
        DOCTOR, NURSE, PHARMACIST
    }

    @Column(nullable = false)
    private String name;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Type type;
    private UUID userId;
    private String satusehatPractitionerId;
}
