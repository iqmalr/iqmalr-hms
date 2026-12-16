package org.iqmalr.hms.foundation;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.Immutable;

@Getter
@Entity
@Immutable
@Table(name = "m_icd10")
public class Icd10 {
    @Id
    private String code;
    @Column(nullable = false)
    private String description;
}
