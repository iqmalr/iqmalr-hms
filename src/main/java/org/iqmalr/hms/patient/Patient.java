package org.iqmalr.hms.patient;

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

import java.time.LocalDate;

@Getter
@Setter
@Entity
@Table(name = "m_patient")
@SQLDelete(sql = "UPDATE m_patient" + DbBash.SOFT_DELETE_SQL)
@SQLRestriction(DbBash.SOFT_DELETE_FILTER)
public class Patient extends BaseEntity {
    public enum Sex {
        MALE, FEMALE
    }

    public enum PayerType {
        SELF_PAY, BPJS
    }

    @Column(nullable = false, updatable = false)
    private String mrn;
    private String nikEncrypted;
    private String nikHash;
    @Column(nullable = false)
    private String fullName;
    @Column(nullable = false)
    private LocalDate birthDate;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Sex sex;
    private String address;
    private String phone;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PayerType payerType;
    private String bpjsNumber;
    @Column(insertable = false, updatable = false)
    private String ihsNumber;
}
