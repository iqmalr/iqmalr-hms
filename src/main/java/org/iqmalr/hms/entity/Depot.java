package org.iqmalr.hms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "m_depot")
public class Depot extends FacilityEntity {
    @Column(nullable = false)
    private String name;
}
